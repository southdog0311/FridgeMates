# FridgeMates 開發與測試指南

[專案首頁](../README.md) · [架構與資料流](../ARCHITECTURE.md) · [體驗資料操作](../docs/DEMO.md)

以下命令從專案根目錄以 Windows PowerShell 執行。Android 測試請使用專用模擬器，避免覆蓋日常裝置上的測試版或改動提醒設定。

## 1. 建置 Android App

使用 Android Studio 開啟專案，準備 JDK 17、Android SDK 35 與 Platform Tools。確認 JAVA_HOME 指向 JDK。最低支援 Android 8.0，版本設定見 [app/build.gradle.kts](../app/build.gradle.kts)。

```powershell
.\gradlew.bat :app:assembleDebug :app:testDebugUnitTest :app:lintDebug
```

- APK 位於 `app/build/outputs/apk/debug/app-debug.apk`。
- 單元測試報告位於 `app/build/reports/tests/testDebugUnitTest/index.html`。
- Lint 報告位於 `app/build/reports/lint-results-debug.html`。建置成功仍可能有警告。

沒有 Firebase 設定檔時可直接使用本機清單，從「我的 → 首頁、提醒與外觀 → 關於 FridgeMates」進入體驗空間。

### 選用的雲端共用設定

1. 在自己的 Firebase 專案註冊 Android 套件 `tw.fridgemates.app`，啟用電子郵件與密碼登入及 Cloud Firestore。
2. 將下載的設定檔放在 `app/google-services.json`。使用 Google 登入還需設定自己的簽章 SHA-1 與 OAuth 用戶端。
3. 先在本機驗證規則，確認 Firebase 目標專案後才部署。不要將本機設定、簽章金鑰、測試資料庫或憑證提交到 Git。

## 2. 單獨驗證 Firestore 權限

準備 Node.js、pnpm 與 Java。首次安裝依賴及下載模擬器需要網路。以 [鎖定檔](firestore/pnpm-lock.yaml) 安裝套件。

```powershell
pnpm --dir tests/firestore install --frozen-lockfile
pnpm --dir tests/firestore test
```

[規則測試](firestore/rules.test.cjs) 使用本機 Firestore 模擬器與 demo-fridgemates 專案，涵蓋不同身分的讀寫與庫存限制。確認輸出中 fail 為 0。請等待模擬器結束後再執行下一節，避免占用相同連接埠。

## 3. 執行 Android 整合測試

先完成上一節的相依套件安裝。啟動 Android 模擬器，將下方序號換成 adb 列出的裝置。若 SDK 安裝在其他位置，可傳入 -SdkRoot。

```powershell
adb devices
.\tests\android\Run-DeviceQa.ps1 -Serial emulator-5554
```

[PowerShell 腳本](android/Run-DeviceQa.ps1) 會建置 App 與測試 APK、執行單元測試和 Lint、安裝 APK，並透過 adb reverse 轉送 Firestore 8089 與 Auth 9099。[測試啟動程式](android/run-instrumentation.cjs) 會檢查 Android 測試結果。這套流程不會部署正式 Firebase 規則。

- 使用 -Offline 只會限制 Gradle 從快取取得依賴。若缺套件，先完成一般建置。
- 若出現連接埠衝突，先檢查 `adb reverse --list` 和執行中的 Firebase 模擬器。先確認現有映射的用途。
- 在專用模擬器允許通知，保持未登入、本機清單為空、關閉體驗小工具預覽。ReminderAlarmTest 有前置條件；檢查測試日誌是否出現略過，不能只看總數。

## 4. 依修改範圍選擇回歸測試

| 修改範圍 | 檢查重點 |
| --- | --- |
| 首頁與表單 | HomeLayoutTest、ViewModelsTest。檢查份數、預留標記、表單驗證及版面順序。 |
| 共用與核准 | CooperationTest、CloudSyncTest。確認未授權取用失敗、預留後無法取用、同一申請不會重扣。 |
| 儲存與照片 | FoodDatabaseTest、PhotoEncodingTest。驗證資料遷移與圖片編碼。 |
| 食物圖標 | FoodArtTest、FoodIconRenderingTest。檢查關鍵字優先順序及向量圖繪製。 |
| 通知與小工具 | ReminderWindowTest、WidgetSnapshotTest、ReminderAlarmTest。檢查跨日、勿擾、數量和清空。 |

### 4.6.0 精簡模式手動驗收

1. 在體驗空間記下首頁區塊順序與一筆食物的數量。由左上角 ☰ 開啟「精簡模式」。
2. 確認首頁隱藏快捷區塊。點食物展開操作，再按「收合」，不應改變庫存。
3. 按「＋」展開「更多設定」，確認照片、圖示與批次新增入口。圖示選擇需要先填品名並保持照片空白。
4. 重新開啟 App，確認精簡模式仍啟用。從「我的 → 首頁、提醒與外觀」關閉，原有區塊順序與食物數量應維持不變。
