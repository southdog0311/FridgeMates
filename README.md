# FridgeMates

給宿舍、家庭和辦公室的 Android 食物管理 App。把冰箱、食物櫃和零食架放進同一份清單，標記持有人、位置與到期日。每筆食物可設定為個人專用、自由取用、取用前詢問或公費採購。

## 4.5.1 文件

- 使用說明書 [PDF](docs/FridgeMates-4.5.1-USER.pdf) · [Markdown](docs/USER_GUIDE.md)
- 技術實作說明 [PDF](docs/FridgeMates-4.5.1-TECHNICAL.pdf) · [Markdown](docs/TECHNICAL_GUIDE.md)

## 先試玩

登入頁下方點「先體驗看看」，或從「我的 → 首頁、提醒與外觀 → 關於 FridgeMates → 體驗空間」進入。三樓茶水間已放入模擬成員、食物、採購、清櫃回覆和取用紀錄。可切換角色、試用桌面小工具，並從側邊選單重設。

- [完整體驗指南](docs/DEMO.md)
- [商品條碼測試卡](docs/barcode-test.png)
- [完整版本日誌](CHANGELOG.md)

![桌面食物櫃小工具](docs/widget.png)

## 功能

- **空間**：共用清單、分區與層架、成員管理及限時邀請碼。
- **食物**：到期篩選、批次新增、照片與條碼、取用紀錄、復原及回收桶。
- **協作**：採購認領、清櫃日、提醒、個人名片與每月報告。
- **個人化**：四款場景、深色模式與桌面小工具。

## 本機建置

需要 Android Studio、JDK 17、Android SDK 35。App 支援 Android 8.0 以上。

```powershell
.\gradlew.bat :app:assembleDebug :app:testDebugUnitTest :app:lintDebug
```

APK 位於 `app/build/outputs/apk/debug/app-debug.apk`。沒有 Firebase 設定檔時可使用本機清單和體驗空間。

### 啟用雲端共用

1. 在自己的 Firebase 專案新增套件 `tw.fridgemates.app`，啟用 Email/Password Authentication 與 Cloud Firestore。
2. 把 Firebase 提供的 `google-services.json` 放到 `app/`。若啟用 Google 登入，也需為自己的簽章設定 SHA-1 與 OAuth 用戶端。
3. 驗證規則後部署 `firestore.rules` 到自己的 Firebase 專案，再建置 APK。

Firebase 設定檔和本機資料不納入 Git。App 的訪客資料和體驗資料分開存於 Room／本機偏好設定。正式共用空間會透過 Firestore 同步。

## 測試

先安裝 `tests/firestore/package.json` 的開發相依套件，再啟動 Android 模擬器並執行：

```powershell
.\tests\android\Run-DeviceQa.ps1 -Serial emulator-5554
```

裝置測試以本機 Firebase Auth 和 Firestore 驗證雙帳號共用、權限與復原，也驗證資料庫遷移和照片編碼。Firestore 規則測試可在 `tests/firestore` 執行 `npm test`。

## 商品資料

辨識順序為本機已存品名、台灣離線索引、全球線上查詢。離線索引由 Open Food Facts 所提供的開放資料產出，當前版本包含 8,845 筆有效條碼和品名。全球線上查詢需要網路，涵蓋程度取決於公用資料庫。未收錄的商品可輸入品名並儲存，下次在同一裝置使用同一帳號掃描時可讀取。

資料庫來源、授權與可重建步驟請見 [資料索引說明](app/src/main/assets/catalog/LICENSE.txt) 和 [索引建置程式](tools/build_barcode_catalog.py)。資料庫依 ODbL 1.0、個別內容依 DbCL 1.0 提供。離線智慧菜單可選食材並產生料理步驟與另備清單。這項功能與裝置端辨識都不用付費 Gemini 服務。

