#!/bin/bash
# Gradle 8.9 / AGP 8.7 を動かせる JDK（17 か 21）を探して JAVA_HOME に入れる。source して使う。
# gradle.properties の org.gradle.java.home は環境ごとに違うため使わない。
# 実際に java -version が通るかで判定する（別アーキテクチャ用の JDK は「Bad CPU type」で動かないため）。
kikkake_jdk_ok() {
  local home="$1"
  [ -n "$home" ] && [ -x "$home/bin/java" ] || return 1
  local version
  version="$("$home/bin/java" -version 2>&1 | head -1)" || return 1
  case "$version" in
    *'"17'*|*'"21'*) return 0 ;;
    *) return 1 ;;
  esac
}

kikkake_find_jdk() {
  local candidates=()
  [ -n "${KIKKAKE_JAVA_HOME:-}" ] && candidates+=("$KIKKAKE_JAVA_HOME")
  [ -n "${JAVA_HOME:-}" ] && candidates+=("$JAVA_HOME")
  if [ -x /usr/libexec/java_home ]; then
    local v
    for v in 17 21; do
      local found
      found="$(/usr/libexec/java_home -v "$v" 2>/dev/null)" && candidates+=("$found")
    done
  fi
  candidates+=(
    /Library/Java/JavaVirtualMachines/temurin-17.jdk/Contents/Home
    /Library/Java/JavaVirtualMachines/temurin-21.jdk/Contents/Home
    /opt/homebrew/opt/openjdk@17
    /opt/homebrew/opt/openjdk@21
    /usr/lib/jvm/temurin-17-jdk-amd64
    /usr/lib/jvm/temurin-21-jdk-amd64
    /usr/lib/jvm/java-17-openjdk-amd64
    /usr/lib/jvm/java-21-openjdk-amd64
  )
  local home
  for home in "${candidates[@]}"; do
    if kikkake_jdk_ok "$home"; then
      echo "$home"
      return 0
    fi
  done
  return 1
}

if ! KIKKAKE_FOUND_JDK="$(kikkake_find_jdk)"; then
  echo "JDK 17 か 21 が見つかりません（このマシンで動くもの）。KIKKAKE_JAVA_HOME で場所を指定してください。" >&2
  return 1 2>/dev/null || exit 1
fi
export JAVA_HOME="$KIKKAKE_FOUND_JDK"
