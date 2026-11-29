# SOT Tracker — Battery Telemetry & Screen-On Time Monitor

**Current Stable Release:** `v3.38` by **IbnAlHaythamLab**  
**Support Development:** [Support on Ko-fi](https://ko-fi.com/ibnalhaythamlab)

---

## About the App

**SOT Tracker** is a lightweight, privacy-focused Android utility designed to give you a clear, realistic picture of your **Screen-On-Time (SOT)**, fractional charging habits, and battery behavior in everyday use—without background bloat, ads, or telemetry.

### Key Features (v3.38)
* **Accurate SOT & Sleep Tracking:** Separates screen-on time, screen-off sleep time, and fractional charge cycles since last unplug.
* **Smoothed Runtime Estimates:** Stabilized Screen-On and Mixed-Use runtime estimates (to `0%` and `20%`) formatted cleanly in hours and minutes (`Xh YYm`) without distracting seconds.
* **Real-Time Telemetry & Alerts:** Monitors battery voltage (`V`), electric current (`mA`), temperature (`°C` with peak tracking), and per-hour drain rates, with customizable charge-limit and thermal alerts.
* **Automation & System Tab:** Local smart-plug webhook cutoff triggers, customizable live notification layout, and background service resilience.
* **Local Backup & Privacy:** Offline operation with `JSON` session backup/restore and zero analytics or telemetry.

---

## Screenshots

| Screen-On Time & Battery Telemetry | Battery Care Advisor & Alerts Log |
| :---: | :---: |
| <img width="1272" height="2651" alt="Screen-On Time & Battery Telemetry" src="https://github.com/user-attachments/assets/b50d4e6e-eca1-47fc-b201-ef1ff531fb8e" /> | <img width="1272" height="2639" alt="Battery Care Advisor & Alerts Log" src="https://github.com/user-attachments/assets/fd45cd0a-54a7-4fb1-af84-211b03f7be7e" /> |

| Charging Summary & Session History | Charging Speed & Charge Cycles |
| :---: | :---: |
| <img width="1271" height="2291" alt="Charging Summary & Session History" src="https://github.com/user-attachments/assets/09afbb32-87f8-411b-aa7a-15c11fad48d5" /> | <img width="1271" height="2646" alt="Charging Speed & Charge Cycles" src="https://github.com/user-attachments/assets/5ca44aa1-375e-4a32-ab3d-781ebbf0856c" /> |
---

## Direct Installation (Android)

1. Go to the **Releases** section of this repository and download **`SOTTracker-v3.38.apk`** from **Assets**.
2. Open the downloaded APK file on your Android device.
3. If prompted, allow installation from unknown sources for your browser or file manager, then tap **Install**.

---

## Building from Source

1. Open the project in **Android Studio**.
2. Run **Build > Clean Project** followed by **Build > Generate Signed App Bundle or APK** (or **Build APK(s)**).
3. Install the generated APK on supported Android devices.

---

## Support

If **SOT Tracker** is useful in your daily setup, you can optionally support ongoing maintenance and new updates on Ko-fi:

* **Ko-fi:** [https://ko-fi.com/ibnalhaythamlab](https://ko-fi.com/ibnalhaythamlab)



