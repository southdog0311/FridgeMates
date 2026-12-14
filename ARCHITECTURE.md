# FridgeMates MVVM 架構

畫面事件 → ViewModel → Repository → Room / Firebase

資料變更 → Repository Flow → ViewModel 的可觀察狀態 → Compose 重繪

## 職責對照

| 層次 | 檔案 | 責任 |
| --- | --- | --- |
| View | MainActivity、GroupsScreen、FridgeScreen、FoodForm | 顯示狀態、接收輸入、呼叫 ViewModel；啟動 Google 帳號選擇、相機、相簿和 QR 掃描等平台介面 |
| ViewModel | AuthViewModel | 登入、註冊、訪客、登入狀態、錯誤與處理中狀態 |
| ViewModel | GroupsViewModel | 群組清單、建立與加入、邀請碼驗證、目前選取群組 |
| ViewModel | FridgeViewModel | 食物清單與篩選、同步與重試、儲存、取用、吃完、丟棄和刪除 |
| ViewModel | FoodFormViewModel | 表單草稿、日期與數量驗證、產生待儲存資料 |
| Model / Repository | Repositories、FoodStore、FoodQueries | 資料介面、Firebase 實作、Room 持久化、交易及食物規則 |
| Background | ExpiryWorker | 獨立的背景到期檢查與通知，不依賴畫面 ViewModel |

## 狀態與生命週期

ViewModel 使用 Compose `mutableStateOf` 提供可觀察狀態；資料層以 `Flow` 提供資料變更。Compose 會讀取狀態並重繪。`viewModelScope` 負責非同步操作，避免每次畫面重繪重新啟動資料工作。

`ViewModelScope.kt` 為每個登入帳號、群組及表單建立獨立的 ViewModelStore。旋轉畫面時保留 ViewModel；離開畫面、切換群組或登出時清除該畫面的 Store，取消工作並移除 Firebase 監聽。App 的持久資料仍由 Room／Firestore 保存；未儲存的 ViewModel 草稿保留至畫面離開或程序結束。

捲動位置、選單展開、日曆顯示、掃描器和相機結果等純介面狀態仍由 Compose 管理。Firebase 的群組文件會先轉成 `FridgeGroup`，畫面不直接讀取 Firestore DocumentSnapshot。

Repository 透過介面注入 ViewModel，測試可使用假資料來源，不必連到實際 Firebase。`FoodStore` 是 `FoodRepository` 的實作，整合本機資料、雲端交易和離線快取。

## 驗證

`ViewModelsTest` 驗證不存在的日期、儲存失敗與重試、重複送出防護、取用時使用最新食物、同步重試與監聽清理、群組邀請碼和登入狀態切換。原有食物規則與到期判斷測試繼續保留。

執行：`gradlew.bat :app:assembleDebug :app:testDebugUnitTest :app:lintDebug`

對外說明可使用：「本專案採用 MVVM，Compose 負責 UI，ViewModel 管理畫面狀態與操作流程，Repository 封裝 Room 和 Firebase 資料存取。」

## 3.0.3 展示空間與商品資料

- `DemoPantry` 以 Room 的 `demo` scope 保存展示食物，並以獨立的偏好設定保存展示成員、層架和採購。三個模擬身份共用展示資料，並沿用實際庫存操作的權限檢查。
- `BarcodeCatalog` 依序查詢個人本機品名、隨 APK 提供的唯讀 SQLite 索引，以及 Open Food Facts 的線上 API。使用者的補登資料與開放資料索引分開儲存。
- `PantryWidget` 只顯示統計數字。一般模式按登入帳號區分快取，展示模式另外保存。App 的 `ExpiryWorker` 使用 WorkManager 更新數字。
