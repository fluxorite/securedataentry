<div align="center">

# 📱 SecureDataEntry 1.1 (Android App)

**Offline Local Vault & Record Manager for Android**

![Platform](https://img.shields.io/badge/Platform-Android-3DDC84?style=for-the-badge&logo=android&logoColor=white)
![Android Version](https://img.shields.io/badge/Android-7.0%2B-3DDC84?style=for-the-badge)
![Language](https://img.shields.io/badge/Language-Kotlin-7F52FF?style=for-the-badge&logo=kotlin&logoColor=white)
![Mode](https://img.shields.io/badge/Mode-100%25%20Offline-0A66C2?style=for-the-badge)
![Permissions](https://img.shields.io/badge/Permissions-None-2EA44F?style=for-the-badge)

</div>

---

### ⚠️ Critical Warning: Password & Data Loss Risk

- Database password is set **once** during initial setup.
- If you forget the password, you will lose access to your data, resulting in a serious **data loss** risk.
- Always keep a regular **CSV backup (`Export CSV`)** inside the app beforehand.
- Importing a CSV file adds valid records and encrypts them into the app's local vault.
- **Note:** Files created with `Export CSV (not encrypted)` are **not encrypted**, so store them in a safe place.

---

## ✨ Overview

**DataEntry** is an offline Android application built for storing records locally, searching entries, viewing statistics, and handling CSV backups.

- 📱 **Compatibility:** Supports **Android 7.0 (Nougat)** and above.
- 🔒 **100% Offline:** Works completely without an internet connection.
- 🛡️ **Zero Permissions:** Requires no app permissions.
- 📉 **Zero Background Data:** Uses no background data.

---

## 🚀 App Workflow & Features

### 1. Initial Security Setup
- Set a password (minimum **8 characters**) and confirm it.
- Tap **`Create database`** to initialize the local vault.

### 2. Home & Search
- Search records by **Name**, **Mobile**, **Mail**, and **Address**.
- View the record count (e.g., `1 of 1 record(s)`) and tap **`+`** to add a new entry.
- Use **`Edit`** on a record card to fix an incorrect entry, or **`Delete`** to remove a record.

### 3. New Entry Validation Rules

| Field | Rule / Format | Requirement |
| :--- | :--- | :--- |
| **Name** | Letters only, min 2 characters | Required |
| **Age** | Number between 1 and 120 | Required |
| **Address** | Min 3 characters | Required |
| **Mobile** | 10 digits, starts with 6-9 (`+91` allowed) | Required |
| **Mail** | Valid email format (e.g., `name@gmail.com`) | Required |
| **Others** | Optional notes / details | Optional |

- Tap **`Save`** to store the entry or **`Cancel`** to go back.

### 4. Menu Options (`⋮`)
- **Statistics:** View data statistics.
- **Import CSV:** Import records from a CSV file (automatically encrypted when imported into the app). Only CSV files matching the app's exact column structure (`Name,Age,Address,Mobile,Mail,Others`) and validation rules are supported; existing data must follow this same format, and duplicate mobile numbers or emails are skipped automatically.
- **Export CSV (not encrypted):** Export records to an unencrypted CSV file.
- **Change password:** Change the existing password.
- **Lock:** Lock the app.

---

## 📂 Repository Structure & Release

**Project Structure:**

```
.
├── app
│   ├── build.gradle.kts
│   └── src
│       └── main
│           ├── AndroidManifest.xml
│           ├── java
│           │   └── com
│           │       └── example
│           │           └── securedataentry
│           │               ├── DataEntry.kt
│           │               └── MainActivity.kt
│           └── res
│               └── drawable
│                   └── ic_launcher.xml
├── BUILD.txt
├── build.gradle.kts
├── settings.gradle.kts
├── LICENSE
└── README.md
```

**Build:**

```
gradle assembleDebug --console=plain
```

**APK Release:** The `.apk` release is available in the **Releases** section.

---

**Author:** HANSRAJ
**Repository:** https://github.com/fluxorite/securedataentry
