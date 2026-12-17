# FridgeMates 技術實作說明

Android 版 4.5.1 ｜ 程式基準 e88b9cf ｜ 適用於開發、維護與專案交接

## 架構與執行邊界

FridgeMates 以 Kotlin 和 Jetpack Compose 建構單一 Activity 的 Android 應用。畫面從 ViewModel 讀取狀態，資料來源依使用模式切換。本文的 Kotlin 檔名均相對於 `app/src/main/java/tw/fridgemates/app/`。

### 一筆資料如何出現在畫面

**雲端讀取**　Firestore 快照 → FoodStore → FridgeViewModel → Room → Flow → Compose 重組。

**使用者寫入**　Compose 事件 → ViewModel → FoodStore → Room 或 Firestore 交易。雲端模式等待監聽結果回寫本機清單。

| 責任 | 主要程式與設計 |
| --- | --- |
| 啟動與工作階段 | MainActivity.kt 判斷 Firebase 設定、登入狀態與體驗入口。沒有 Firebase 設定時直接使用本機清單。 |
| 畫面與狀態 | FridgeScreen.kt 管理頁面、抽屜和對話框。FridgeViewModel.kt 負責清單、篩選和寫入狀態。 |
| 生命週期 | ViewModelScope.kt 以畫面鍵保存 ViewModelStore。旋轉時保留，畫面移除時清理。 |
| 資料存取 | Repositories.kt 定義帳號、群組與食物介面。FoodStore.kt 處理資料庫、快照和庫存交易。 |
| 協作與偏好 | SpaceBoard.kt 管理共用動態及本機偏好。Cooperation.kt 處理申請和預留。 |

### 為何體驗模式不會取代訪客清單

體驗模式使用獨立的 DEMO_SCOPE。MainActivity 在 CloudSession 內切換體驗畫面，保留登入層的 AuthViewModel。若在外層移除整個 CloudSession，畫面清理機制也會移除訪客狀態。

## 儲存模型與同步流程

### 本機資料與雲端快取

Room 的 FoodDatabase 使用第 3 版結構。foods 表以 `(scope, id)` 為複合主鍵。訪客使用 local，體驗使用 DEMO_SCOPE，共用空間依帳號與群組組成 `cloud:{uid}:{groupId}`。

Food 保留持有人、位置、期限、數量、狀態、分享方式、照片及歷史。日期以 epoch day 儲存；NO_DATE 為 2932896。歷史在本機使用 JSON，在雲端使用事件陣列。

### Firestore 路徑

| 文件路徑 | 內容及用途 |
| --- | --- |
| groups/{groupId} | name、members、adminId、invite、until。以 members 陣列查詢已加入空間。 |
| groups/{groupId}/foods/{foodId} | 單筆食物與歷史。更新庫存時在交易內重讀目前數量。 |
| groups/{groupId}/board/{id} | kind、text、value、author、at。依類型承載名片、採購、詢問、清櫃與回覆。 |
| groups/{groupId}/proofs/{uid} | 加入有邀請碼的空間時，提供對應 token 供規則驗證。 |

### 同步時序

1. FoodStore.syncEvents 將快照監聽包成 callbackFlow，包含 metadata 變更，結束收集時移除監聽。
2. 快取快照只傳遞 Cached 狀態。伺服器快照轉為 Food 清單，交給 replaceCache。
3. replaceCache 在同一筆 Room 交易中清除該 scope 再 upsert，DAO 的 Flow 驅動畫面。其他 scope 保留。

> Firestore SDK 使用記憶體快取。Room 提供已同步清單的本機副本。需要雲端交易的修改在離線時可能失敗，目前沒有完整的離線寫入佇列及衝突合併。

## 授權、交易與庫存一致性

### 權限驗證

Firebase Authentication 提供 uid。FirestoreGroupRepository 建立空間時產生群組 ID、隨機邀請 token 與七天期限。加入時以批次寫入 proof 和 members，firestore.rules 使用 getAfter 驗證同一批寫入的憑證。舊式無 invite 欄位的群組另有相容路徑。

群組成員可讀取該空間的食物。shared 控制其他成員能否取用；ASK 必須搭配 shared=false，FUND 必須搭配 shared=true。持有人能修改自己的資料。管理員對過期品另有清理權限，過期判定使用台北日期。

### 庫存操作如何避免覆蓋

1. FoodStore.act 讀取交易當下的文件。applyFoodAction 先以 actorId 與 operationId 檢查是否重複，再驗證狀態、數量及資格。
2. TAKE 減一份，EAT 和 DISCARD 扣除全部剩餘份數。數量歸零後狀態改為 eaten 或 discarded。交易只更新 quantity、state 和 history。
3. 編輯表單由 mergedFood 合併欄位，保留交易中讀到的庫存與歷史。批次新增最多 30 筆，雲端交易先完成全部讀取再寫入。

### 代扣、拒絕與預留

Cooperation.kt 以詢問 ID、作者和時間產生固定回覆 ID。雲端交易檢查申請仍存在、申請者仍在群組、申請尚未回覆，並驗證食物持有人。核准時以持有人身分寫入 TAKE 和 plan 回覆；拒絕只寫回覆。申請者沒有取得持續取用權。

預留將整筆食物改為個人模式，另存原本的取用方式。解除時比對編輯時間與預留紀錄。一般編輯會使舊的預留標記失效。

> 雲端回覆與庫存更新共用交易。本機體驗先寫 Room、再寫偏好設定，兩者沒有跨儲存系統的原子性。安全規則限制寫入者，回覆文案與申請流程仍有部分由客戶端判斷。

## 通知、桌面小工具與背景執行

### 更新來源

| 觸發條件 | 處理路徑 |
| --- | --- |
| 目前空間的庫存變更 | FridgeScreen 觀察食物與協作資料。本機可直接儲存快照，再要求背景工作彙整。 |
| 其他空間的變更 | QuickPantry.kt 監聽本人食物及指定 board 類型。變動後等 450 毫秒合併連續事件，畫面移除即解除監聽。 |
| 手動刷新與定期檢查 | PantryWidget 發送唯一單次工作 refresh-reminders，採 REPLACE。ReminderPrefs 另排每 15 分鐘一次的週期工作。 |
| 跨日及系統事件 | ReminderAlarm 以 setAndAllowWhileIdle 安排下一個午夜、提醒時間或勿擾結束時間。開機、更新、時間或時區改變會重新安排。 |

### 彙整與呈現

ExpiryWorker 讀取提醒偏好。訪客讀 Room；登入後從伺服器查詢所屬群組，再查本人庫存和需要的協作資料。遇到 Firestore 例外則要求重試。發布前重新確認帳號，避免切換帳號後使用上一個人的快照。

WidgetSnapshot.kt 區分一般與體驗快照。PantryWidget.kt 透過 RemoteViews 更新 Android 桌面，依可用尺寸控制標題、時間和清單。品名預設隱藏，啟用後最多儲存三筆即期項目。

### 數字不同時先對照範圍

- 首頁使用目前空間的有效庫存與固定三天門檻。通知中心取目前空間的本人庫存及個人門檻。
- 小工具在登入狀態跨群組彙整本人的食物。體驗預覽則讀取獨立快照。
- 每日提醒依帳號、通知 ID 和日期去重。仍在通知列的提醒可靜默更新數量。

> 週期工作不是送達時限。程序停止後沒有持續的即時監聽，也未接入伺服器推播。省電策略、網路與空間數量都會影響延遲和讀取量。

## 辨識、推薦與報表

### 條碼查詢順序

Extras.kt 透過 ScanContract 取得內容，處理 UPC-E 展開與校驗。BarcodeCatalog.kt 依序檢查本機記住的名稱、內建台灣商品資料，再向 Open Food Facts 查詢。若本機已命中，就不需要對外查詢該條碼。

查詢不到品名時允許手動填寫。成功儲存後，FridgeScreen 將條碼與名稱寫入依使用者區隔的偏好設定。條碼只協助識別商品，保存期限由使用者提供。

### 三種不同的辨識與建議

| 功能 | 實作方式與限制 |
| --- | --- |
| 食物圖示 | FoodIcons.kt 依有順序的關鍵字比對 64 款向量圖示。自訂鍵經品名正規化後放入目前 scope 的偏好設定。無匹配時使用收納盒。 |
| 照片 | FoodMedia.kt 縮放與壓縮 JPEG。Extras.kt 使用 ML Kit 圖像標籤提供候選資訊。儲存到共用食物的照片會隨資料同步。 |
| 智慧菜單 | PantryRecipes.kt 篩選本人或可共用且未過期的食材，再以本機規則組合建議、另備材料與步驟。此流程不呼叫生成式 AI。 |

### 從事件算出利用率

PantryOps.kt 的 undoLast 僅允許本人在五分鐘內復原該筆食物的最後一次有效操作。系統追加 UNDO 事件，保留原歷史。effectiveEvents 依序折疊事件，遇到 UNDO 就移除前一筆有效事件。

MorePages.kt 將有效事件依裝置時區歸入月份，排除回收桶。HomeLayout.kt 從每月 1 日開始按七天分組，最後一組可以不足七天。利用率以享用份數除以享用與丟棄總份數；總份數為零時顯示空狀態。

> 數量單位是「份」。報表不能直接推算重量、採購支出或浪費金額。

## 建置、測試與維護

### 開發環境

在專案根目錄使用 Android Studio、JDK 17、Android SDK 35 與 Gradle Wrapper。最低支援 API 26。下列命令適用於 Windows PowerShell。

```powershell
.\gradlew.bat :app:assembleDebug :app:testDebugUnitTest :app:lintDebug
```

Debug APK 輸出至 `app/build/outputs/apk/debug/app-debug.apk`。需要雲端整合時，使用自己的 Firebase 專案設定，套件名稱為 tw.fridgemates.app。不要提交本機設定、簽章金鑰或憑證。

### 驗證多人流程

啟動 Android 模擬器，確認 adb 裝置序號。安裝 tests/firestore 的 Node 依賴，並備妥 Firebase 模擬器。以下範例使用 emulator-5554。

```powershell
.\tests\android\Run-DeviceQa.ps1 -Serial emulator-5554 -Offline
```

腳本以 demo-fridgemates 執行本機 Auth 和 Firestore 模擬器，透過 adb reverse 轉送 9099 和 8089。-Offline 僅指定 Gradle 使用離線快取；首次建置若缺依賴，先完成一般建置。

| 修改範圍 | 優先檢查 |
| --- | --- |
| 申請與庫存 | CooperationTest、CloudSyncTest。驗證他人不能直接取用、預留有效、重複核准不重扣。 |
| 通知與小工具 | ReminderWindowTest、WidgetSnapshotTest、ReminderAlarmTest。檢查跨日、勿擾、數量與清空。 |
| 圖示及統計 | FoodArtTest、FoodIconRenderingTest、HomeLayoutTest。檢查品名優先順序、繪製及月底邊界。 |

### 維護注意事項

現行規則限制每份食物文件的 history 最多 1,000 筆事件。長期使用時應監測事件量與文件大小。調整欄位前同步檢查 Room 遷移、Firestore 規則與舊版相容性。模擬器通過仍需另測實際手機的待機、網路中斷與背景限制。
