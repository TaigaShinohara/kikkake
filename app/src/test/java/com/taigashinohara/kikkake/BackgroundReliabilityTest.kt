package com.taigashinohara.kikkake

import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.TransportInfo
import android.net.wifi.WifiInfo
import org.robolectric.shadows.ShadowNetwork
import org.robolectric.shadows.ShadowNetworkCapabilities
import android.Manifest
import android.app.Application
import android.app.Notification
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.location.Location
import android.os.SystemClock
import androidx.test.core.app.ApplicationProvider
import androidx.work.Configuration
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.WorkQuery
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

// 裏での実行の確実性（時刻・場所・現在地）の回帰テスト
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class BackgroundReliabilityTest {
    private val app get() = ApplicationProvider.getApplicationContext<Application>()
    private val store get() = MacroStore(app)
    private val originalProbe = Engine.locationProbe
    private val originalStarter = MacroRunService.startForeground

    @Before
    fun reset() {
        for (name in listOf("state", "preferences", "macros")) {
            app.getSharedPreferences(name, Context.MODE_PRIVATE).edit().clear().commit()
        }
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        if (!WorkManager.isInitialized()) WorkManager.initialize(app, Configuration.Builder().build())
        while (shadowOf(app).nextStartedService != null) Unit
    }

    @After
    fun restore() {
        Engine.locationProbe = originalProbe
        MacroRunService.startForeground = originalStarter
    }

    // ---- 判定ロジック ----

    @Test
    fun placePointReadsArriveAndLeaveParams() {
        assertEquals(35.5 to 139.25, Logic.placePoint("arrive@35.5,139.25"))
        assertEquals(35.5 to 139.25, Logic.placePoint("leave@35.5,139.25@家"))
        assertNull(Logic.placePoint("arrive@"))
        assertNull(Logic.placePoint("arrive@95,139"))
        assertNull(Logic.placePoint("arrive@35,abc"))
    }

    @Test
    fun placeInsideUsesAccuracyAndKeepsThePreviousAnswerWhenUnsure() {
        assertEquals(true, Logic.placeInside(150f, 30f, null))
        assertEquals(false, Logic.placeInside(260f, 30f, null))
        // 境目（誤差の円が半径をまたぐ）では前回のまま
        assertNull(Logic.placeInside(190f, 30f, null))
        assertEquals(true, Logic.placeInside(190f, 30f, true))
        assertEquals(false, Logic.placeInside(190f, 30f, false))
    }

    @Test
    fun placeFiresOnlyOnARealCrossingInTheRightDirection() {
        // 着いたら
        assertTrue(Logic.placeFires(before = false, inside = true, leave = false))
        assertFalse(Logic.placeFires(before = true, inside = false, leave = false))
        assertFalse(Logic.placeFires(before = true, inside = true, leave = false))
        // 離れたら
        assertTrue(Logic.placeFires(before = true, inside = false, leave = true))
        assertFalse(Logic.placeFires(before = false, inside = true, leave = true))
        // 位置更新の最初の観測では動かさないが、ジオフェンスの出入りは本物の出入りなので動かす
        assertFalse(Logic.placeFires(before = null, inside = true, leave = false))
        assertTrue(Logic.placeFires(before = null, inside = true, leave = false, confirmedTransition = true))
        assertFalse(Logic.placeFires(before = null, inside = true, leave = true, confirmedTransition = true))
    }

    @Test
    fun placeStateRoundTrips() {
        val state = mapOf("1:10" to true, "2:-5" to false)
        assertEquals(state, Logic.parsePlaceState(Logic.formatPlaceState(state)))
        assertTrue(Logic.parsePlaceState("").isEmpty())
    }

    @Test
    fun locationUpdatesAreSparseOnlyWhenGeofencesWatch() {
        assertEquals(15 * 60_000L, Logic.placeUpdateIntervalMs(fencesAvailable = true))
        assertTrue(Logic.placeUpdateIntervalMs(fencesAvailable = false) <= 5 * 60_000L)
        assertTrue(Logic.placeUpdateDistanceM(fencesAvailable = false) < Logic.placeUpdateDistanceM(fencesAvailable = true))
    }

    // ---- 場所：ジオフェンスと位置更新が同じ記録を使い、二重に動かない ----

    @Test
    fun geofenceEnterRunsArriveOnceAndTheLaterPollDoesNotRepeatIt() {
        val macro = Macro(41, "家に着いたら", TriggerType.LOCATION, "arrive@35.0,139.0", listOf(ActionItem(ActionType.NOTIFICATION, "おかえり")), enabled = true)
        store.save(listOf(macro))
        val key = Logic.placeKey(macro.id, macro.triggerParam)

        assertEquals(1, Engine.onPlaceTransition(app, listOf(key), inside = true))
        assertEquals(MacroRunService::class.java.name, shadowOf(app).nextStartedService?.component?.className)
        // 同じ知らせが重ねて届いても、もう一度は動かさない
        assertEquals(0, Engine.onPlaceTransition(app, listOf(key), inside = true))

        val before = workCount()
        Engine.checkLocations(app, location(35.0, 139.0))
        assertEquals(before, workCount())
        assertEquals(true, Logic.parsePlaceState(StateStore(app).placeState)[key])
    }

    @Test
    fun geofenceExitRunsLeaveButNotArrive() {
        val leave = Macro(42, "家を出たら", TriggerType.LOCATION, "leave@35.0,139.0", listOf(ActionItem(ActionType.NOTIFICATION)), enabled = true)
        val arrive = Macro(43, "家に着いたら", TriggerType.LOCATION, "arrive@35.0,139.0", listOf(ActionItem(ActionType.NOTIFICATION)), enabled = true)
        store.save(listOf(leave, arrive))
        val keys = listOf(Logic.placeKey(leave.id, leave.triggerParam), Logic.placeKey(arrive.id, arrive.triggerParam))
        assertEquals(1, Engine.onPlaceTransition(app, keys, inside = false))
        val started = shadowOf(app).nextStartedService
        assertEquals(leave.id, started?.getLongExtra(Engine.EXTRA_MACRO_ID, -1L))
        assertNull(shadowOf(app).nextStartedService)
    }

    @Test
    fun pollStillCatchesACrossingTheGeofenceMissed() {
        val macro = Macro(44, "駅に着いたら", TriggerType.LOCATION, "arrive@35.0,139.0", listOf(ActionItem(ActionType.NOTIFICATION)), enabled = true)
        store.save(listOf(macro))
        Engine.checkLocations(app, location(35.01, 139.0)) // 約1.1km 離れた所で最初の観測（動かさない）
        val before = workCount()
        Engine.checkLocations(app, location(35.0, 139.0))
        assertEquals(before + 1, workCount())
    }

    @Test
    fun geofencesAreNotWantedWithoutWatchingOrAlwaysLocation() {
        store.save(listOf(Macro(45, "家", TriggerType.LOCATION, "arrive@35.0,139.0", enabled = true)))
        shadowOf(app).grantPermissions(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_BACKGROUND_LOCATION)
        assertTrue(PlaceFences.desired(app).isEmpty())
        StateStore(app).deviceMonitoringEnabled = true
        assertEquals(setOf(Logic.placeKey(45, "arrive@35.0,139.0")), PlaceFences.desired(app).keys)
        shadowOf(app).denyPermissions(Manifest.permission.ACCESS_BACKGROUND_LOCATION)
        assertTrue(PlaceFences.desired(app).isEmpty())
    }

    // ---- 時刻：アラームからその場で前面サービスへ。断られた時だけ Worker ----

    @Test
    fun timeAlarmStartsTheRunServiceImmediately() {
        val macro = Macro(51, "朝", TriggerType.TIME, "07:00", listOf(ActionItem(ActionType.NOTIFICATION, "おはよう")), enabled = true)
        store.save(listOf(macro))
        val before = workCount()
        AlarmReceiver.handle(app, Intent(app, AlarmReceiver::class.java)
            .putExtra(Engine.EXTRA_MACRO_ID, macro.id)
            .putExtra(Engine.EXTRA_SCHEDULE, macro.scheduleIdentity()))
        val started = shadowOf(app).nextStartedService
        assertEquals(MacroRunService::class.java.name, started?.component?.className)
        assertEquals(macro.id, started?.getLongExtra(Engine.EXTRA_MACRO_ID, -1L))
        assertEquals(before, workCount())
    }

    @Test
    fun refusedForegroundStartFallsBackToTheWorker() {
        MacroRunService.startForeground = { _, _ -> throw IllegalStateException("not allowed") }
        val macro = Macro(52, "朝", TriggerType.TIME, "07:00", listOf(ActionItem(ActionType.NOTIFICATION, "おはよう")), enabled = true)
        store.save(listOf(macro))
        val before = workCount()
        AlarmReceiver.handle(app, Intent(app, AlarmReceiver::class.java)
            .putExtra(Engine.EXTRA_MACRO_ID, macro.id)
            .putExtra(Engine.EXTRA_SCHEDULE, macro.scheduleIdentity()))
        assertEquals(before + 1, workCount())
    }

    @Test
    fun runServiceExecutesTheMacroInTheForeground() {
        val macro = Macro(53, "朝", TriggerType.TIME, "07:00", listOf(ActionItem(ActionType.NOTIFICATION, "サービスから")), enabled = true)
        store.save(listOf(macro))
        val intent = Intent(app, MacroRunService::class.java)
            .putExtra(Engine.EXTRA_MACRO_ID, macro.id)
            .putExtra("identity", macro.executionIdentity())
        val controller = Robolectric.buildService(MacroRunService::class.java, intent).create().startCommand(0, 1)
        assertTrue(shadowOf(controller.get()).isLastForegroundNotificationAttached || shadowOf(controller.get()).lastForegroundNotification != null)
        assertTrue(waitForNotification("サービスから"))
    }

    @Test
    fun runServiceSkipsAnEditedMacro() {
        val macro = Macro(54, "朝", TriggerType.TIME, "07:00", listOf(ActionItem(ActionType.NOTIFICATION, "古い内容")), enabled = true)
        store.save(listOf(macro))
        val intent = Intent(app, MacroRunService::class.java)
            .putExtra(Engine.EXTRA_MACRO_ID, macro.id)
            .putExtra("identity", "stale")
        Robolectric.buildService(MacroRunService::class.java, intent).create().startCommand(0, 1)
        assertFalse(waitForNotification("古い内容", timeoutMs = 800))
    }

    // ---- 現在地・天気：最終位置が無ければその場で測る ----

    @Test
    fun locationNotifyMeasuresOnceWhenNoRecentFix() = runBlocking {
        shadowOf(app).grantPermissions(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_BACKGROUND_LOCATION)
        var probes = 0
        Engine.locationProbe = { _, timeout -> probes++; assertTrue(timeout in 1..Engine.LOCATION_PROBE_TIMEOUT_MS); 35.68123 to 139.76712 }
        val macro = Macro(61, "現在地", TriggerType.TIME, "07:00", listOf(ActionItem(ActionType.LOCATION_NOTIFY)), enabled = true)
        store.save(listOf(macro))
        val result = Engine.execute(app, macro)
        assertEquals(result.message, "ok", result.status)
        assertEquals(1, probes)
        assertTrue(waitForNotification("35.68123"))
    }

    @Test
    fun locationNotifyExplainsAlwaysPermissionWhenBackgroundProbeFails() = runBlocking {
        shadowOf(app).grantPermissions(Manifest.permission.ACCESS_FINE_LOCATION)
        shadowOf(app).denyPermissions(Manifest.permission.ACCESS_BACKGROUND_LOCATION)
        Engine.locationProbe = { _, _ -> null }
        val macro = Macro(62, "現在地", TriggerType.TIME, "07:00", listOf(ActionItem(ActionType.LOCATION_NOTIFY)), enabled = true)
        store.save(listOf(macro))
        val result = Engine.execute(app, macro)
        assertEquals("fail", result.status)
        assertTrue(result.message, result.message.contains("常に許可"))
        // 画面から試した時は「常に許可」を求めない
        val manual = Engine.execute(app, macro, manual = true)
        assertTrue(manual.message, manual.message.contains("現在地を取得できませんでした"))
    }

    @Test
    fun measuringGivesUpQuietlyWithoutPermission() = runBlocking {
        shadowOf(app).denyPermissions(Manifest.permission.ACCESS_FINE_LOCATION)
        assertNull(Engine.measureLatLngOnce(app, 200))
    }

    // エミュレータの Doze 中に fused だけへ頼むと20秒で時間切れになった（2026-12-10）。GPS にも同時に頼む
    @Test
    fun probeAsksTheLowPowerSourceAndGpsTogether() {
        assertEquals(listOf("fused", "gps"), Logic.probeProviders(listOf("passive", "network", "fused", "gps")))
        assertEquals(listOf("network", "gps"), Logic.probeProviders(listOf("passive", "network", "gps")))
        assertEquals(listOf("gps"), Logic.probeProviders(listOf("passive", "gps")))
        assertEquals(listOf("fused"), Logic.probeProviders(listOf("fused")))
        assertTrue(Logic.probeProviders(listOf("passive")).isEmpty())
    }

    @Test
    fun measuringTakesTheGpsAnswerWhenTheLowPowerSourceStaysSilent() = runBlocking {
        shadowOf(app).grantPermissions(Manifest.permission.ACCESS_FINE_LOCATION)
        val lm = app.getSystemService(android.location.LocationManager::class.java)
        shadowOf(lm).setLocationEnabled(true)
        shadowOf(lm).setProviderEnabled(android.location.LocationManager.GPS_PROVIDER, true)
        shadowOf(lm).setProviderEnabled(android.location.LocationManager.NETWORK_PROVIDER, true)
        val measuring = async(Dispatchers.Default) { Engine.measureLatLngOnce(app, 5_000) }
        // network は黙ったまま、GPS だけが答える
        while (!measuring.isCompleted) {
            shadowOf(lm).simulateLocation(location(35.1709, 136.8815))
            delay(50)
        }
        assertEquals(35.1709 to 136.8815, measuring.await())
    }

    // 画面の「今いる場所を使う」も同じ測り方（時間切れ付き）を使う
    @Test
    fun useHereMeasuresWithTheSameProbeWhenNoRecentFix() = runBlocking {
        shadowOf(app).grantPermissions(Manifest.permission.ACCESS_FINE_LOCATION)
        var probes = 0
        Engine.locationProbe = { _, timeout -> probes++; assertTrue(timeout in 1..Engine.LOCATION_PROBE_TIMEOUT_MS); 34.6937 to 135.5023 }
        assertEquals(34.6937 to 135.5023, Engine.currentLatLng(app))
        assertEquals(1, probes)
    }

    @Test
    fun useHerePrefersARecentFixWithoutMeasuring() = runBlocking {
        shadowOf(app).grantPermissions(Manifest.permission.ACCESS_FINE_LOCATION)
        Engine.locationProbe = { _, _ -> throw AssertionError("直近の位置があるのに測った") }
        val lm = app.getSystemService(android.location.LocationManager::class.java)
        shadowOf(lm).setProviderEnabled(android.location.LocationManager.GPS_PROVIDER, true)
        shadowOf(lm).setLastKnownLocation(android.location.LocationManager.GPS_PROVIDER, location(35.0, 135.0))
        assertEquals(35.0 to 135.0, Engine.currentLatLng(app))
    }

    private fun location(lat: Double, lng: Double) = Location("gps").apply {
        latitude = lat
        longitude = lng
        accuracy = 10f
        time = System.currentTimeMillis()
        elapsedRealtimeNanos = SystemClock.elapsedRealtimeNanos()
    }

    private fun waitForNotification(text: String, timeoutMs: Long = 5_000): Boolean {
        val end = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < end) {
            val texts = shadowOf(app.getSystemService(NotificationManager::class.java)).allNotifications
                .mapNotNull { it.extras.getCharSequence(Notification.EXTRA_TEXT)?.toString() }
            if (texts.any { it.contains(text) }) return true
            Thread.sleep(50)
        }
        return false
    }

    // 見守りを始めた時点の Wi-Fi では動かさず、つなぎ直したら1回だけ動かす。名前つきも「どれでも」も同じ
    @Test
    fun wifiAutomationsWaitForARealConnectionAfterWatchingStarts() {
        shadowOf(app).grantPermissions(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_BACKGROUND_LOCATION)
        val connectivity = app.getSystemService(ConnectivityManager::class.java)
        val shadow = shadowOf(connectivity)
        fun wifi(name: String?): NetworkCapabilities = ShadowNetworkCapabilities.newInstance().also {
            shadowOf(it).addTransportType(NetworkCapabilities.TRANSPORT_WIFI)
            if (name != null) {
                val info = WifiInfo.Builder().setSsid(name.toByteArray()).build()
                NetworkCapabilities::class.java.getMethod("setTransportInfo", TransportInfo::class.java).invoke(it, info)
            }
        }
        val macros = listOf("*", "MyHome", "Office").mapIndexed { i, name ->
            Macro(81L + i, "Wi-Fi$i", TriggerType.WIFI_CONNECTED, name, listOf(ActionItem(ActionType.VIBRATE)), enabled = true)
        }
        store.save(macros)
        StateStore(app).deviceMonitoringEnabled = true
        shadow.clearAllNetworks()
        val before = ShadowNetwork.newInstance(701)
        shadow.addNetwork(before, null)
        shadow.setNetworkCapabilities(before, wifi(null))
        val start = macroRuns()

        val service = Robolectric.buildService(DeviceMonitorService::class.java, Intent(app, DeviceMonitorService::class.java))
            .create().startCommand(0, 1)
        shadowOf(android.os.Looper.getMainLooper()).idle()
        val callback = shadow.networkCallbacks.single()
        // 本物の端末では、登録前からの回線の知らせが受け付け開始より遅れて届く
        callback.onAvailable(before)
        callback.onCapabilitiesChanged(before, wifi(null))
        callback.onCapabilitiesChanged(before, wifi("MyHome"))
        callback.onCapabilitiesChanged(before, wifi("MyHome"))
        assertEquals("始めからの Wi-Fi で動いた", start, macroRuns())

        callback.onLost(before)
        val again = ShadowNetwork.newInstance(702)
        callback.onAvailable(again)
        assertEquals("どの Wi-Fi でも動く分だけ", start + 1, macroRuns())
        callback.onCapabilitiesChanged(again, wifi("MyHome"))
        callback.onCapabilitiesChanged(again, wifi("MyHome"))
        assertEquals("名前の合う分が1回だけ加わる", start + 2, macroRuns())
        service.destroy()
    }

    // 終わった分も含めて、自動化が動かされた回数を数える
    private fun macroRuns(): Int = Executors.newSingleThreadExecutor().submit<List<WorkInfo>> {
        WorkManager.getInstance(app).getWorkInfosByTag(MacroRunWorker::class.java.name).get(5, TimeUnit.SECONDS)
    }.get(8, TimeUnit.SECONDS).size

    private fun workCount(): Int = Executors.newSingleThreadExecutor().submit<List<WorkInfo>> {
        WorkManager.getInstance(app).getWorkInfos(
            WorkQuery.Builder.fromStates(listOf(WorkInfo.State.ENQUEUED, WorkInfo.State.RUNNING, WorkInfo.State.BLOCKED)).build()
        ).get(5, TimeUnit.SECONDS)
    }.get(8, TimeUnit.SECONDS).size
}
