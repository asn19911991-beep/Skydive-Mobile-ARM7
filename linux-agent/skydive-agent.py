#!/usr/bin/env python3
"""Skydive Linux status agent. Sends read-only metrics; executes no commands."""
import json
import getpass
import datetime
import os
import platform
import shutil
import socket
import time
import urllib.request

BACKEND_URL = os.environ.get("SKYDIVE_BACKEND_URL", "https://skydive-mobile-arm7.onrender.com").rstrip("/")
AGENT_TOKEN = os.environ.get("SKYDIVE_LINUX_AGENT_TOKEN", "")
INTERVAL = max(20, int(os.environ.get("SKYDIVE_AGENT_INTERVAL", "30")))
ALLOWED_COMMANDS = {"pwd", "whoami", "date", "uname", "uptime", "df", "free"}

def cpu_times():
    with open("/proc/stat", "r", encoding="utf-8") as f:
        fields = f.readline().split()[1:]
    values = [int(v) for v in fields]
    idle = values[3] + (values[4] if len(values) > 4 else 0)
    return sum(values), idle

def cpu_percent(previous):
    time.sleep(0.5)
    current = cpu_times()
    total_delta = current[0] - previous[0]
    idle_delta = current[1] - previous[1]
    if total_delta <= 0:
        return 0.0
    return round(max(0.0, min(100.0, 100.0 * (total_delta - idle_delta) / total_delta)), 1)

def memory_bytes():
    values = {}
    with open("/proc/meminfo", "r", encoding="utf-8") as f:
        for line in f:
            key, raw = line.split(":", 1)
            parts = raw.strip().split()
            if parts and parts[0].isdigit():
                values[key] = int(parts[0]) * 1024
    total = values.get("MemTotal", 0)
    available = values.get("MemAvailable", values.get("MemFree", 0))
    return total, max(0, total - available)

def payload():
    total, idle = cpu_times()
    cpu = cpu_percent((total, idle))
    mem_total, mem_used = memory_bytes()
    disk = shutil.disk_usage("/")
    try:
        with open("/proc/uptime", "r", encoding="utf-8") as f:
            uptime = int(float(f.read().split()[0]))
    except Exception:
        uptime = 0
    return {
        "hostname": socket.gethostname(),
        "platform": platform.system() + " " + platform.release(),
        "architecture": platform.machine(),
        "cpuPercent": cpu,
        "memoryTotalBytes": mem_total,
        "memoryUsedBytes": mem_used,
        "diskTotalBytes": disk.total,
        "diskUsedBytes": disk.used,
        "uptimeSeconds": uptime
    }

def send_status(data):
    request = urllib.request.Request(
        BACKEND_URL + "/v1/linux/heartbeat",
        data=json.dumps(data).encode("utf-8"),
        headers={"Content-Type": "application/json", "x-linux-agent-token": AGENT_TOKEN},
        method="POST"
    )
    with urllib.request.urlopen(request, timeout=15) as response:
        return response.status


def run_diagnostic(command):
    """Run only fixed read-only diagnostics; never invokes a shell."""
    if command not in ALLOWED_COMMANDS:
        return "Komuta izin verilmiyor."
    if command == "pwd":
        return os.getcwd()
    if command == "whoami":
        return getpass.getuser()
    if command == "date":
        return datetime.datetime.now().astimezone().isoformat(timespec="seconds")
    if command == "uname":
        return platform.platform() + " (" + platform.machine() + ")"
    if command == "uptime":
        try:
            with open("/proc/uptime", "r", encoding="utf-8") as f:
                seconds = int(float(f.read().split()[0]))
            return "Çalışma süresi: " + str(seconds) + " saniye"
        except Exception:
            return "Çalışma süresi okunamadı."
    if command == "df":
        disk = shutil.disk_usage("/")
        return "Kök disk: toplam " + str(disk.total) + " bayt, kullanılan " + str(disk.used) + " bayt, boş " + str(disk.free) + " bayt"
    if command == "free":
        total, used = memory_bytes()
        return "RAM: toplam " + str(total) + " bayt, kullanılan " + str(used) + " bayt"
    return "Komut desteklenmiyor."

def poll_terminal():
    request = urllib.request.Request(
        BACKEND_URL + "/v1/linux/terminal/next",
        headers={"x-linux-agent-token": AGENT_TOKEN},
        method="GET"
    )
    try:
        with urllib.request.urlopen(request, timeout=8) as response:
            if response.status == 204:
                return
            task = json.loads(response.read().decode("utf-8"))
        command = task.get("command", "")
        output = run_diagnostic(command)
        result = urllib.request.Request(
            BACKEND_URL + "/v1/linux/terminal/result",
            data=json.dumps({"requestId": task.get("requestId", ""), "output": output[:6000]}).encode("utf-8"),
            headers={"Content-Type": "application/json", "x-linux-agent-token": AGENT_TOKEN},
            method="POST"
        )
        with urllib.request.urlopen(result, timeout=10) as response:
            print("Salt-okunur terminal isteği tamamlandı; HTTP", response.status, flush=True)
    except Exception as exc:
        if getattr(exc, "code", None) not in (204,):
            print("Terminal kuyruğu kontrol edilemedi:", str(exc), flush=True)

def main():
    if not AGENT_TOKEN:
        raise SystemExit("SKYDIVE_LINUX_AGENT_TOKEN ortam değişkeni ayarlı değil.")
    if not BACKEND_URL.startswith("https://"):
        raise SystemExit("SKYDIVE_BACKEND_URL HTTPS olmalı.")
    print("Skydive Linux salt-okunur durum ajanı başlatıldı.")
    last_heartbeat = 0
    while True:
        now = time.time()
        if now - last_heartbeat >= INTERVAL:
            try:
                print("Durum gönderildi; HTTP", send_status(payload()), flush=True)
                last_heartbeat = now
            except Exception as exc:
                print("Bağlantı hatası:", str(exc), flush=True)
        poll_terminal()
        time.sleep(2)

if __name__ == "__main__":
    main()
