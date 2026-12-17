# FridgeMates 4.6.0 架構與資料流

[專案首頁](README.md) · [開發與測試](tests/README.md) · [Kotlin 原始碼](app/src/main/java/tw/fridgemates/app)

Android 應用以 Kotlin、Jetpack Compose 和 MVVM 組織庫存功能。畫面透過 ViewModel 提交操作，食物清單由 Room 的 Flow 驅動。共用空間另有 Firestore 監聽與交易，桌面小工具可在主畫面未開啟時獨立更新。

## 從使用者操作到畫面更新

```mermaid
flowchart TD
    UI["FridgeScreen / FoodForm"] -->|操作| VM["FridgeViewModel"]
    VM -->|儲存或取用| Store["FoodStore"]
    Store -->|本機交易| DB[("Room")]
    Store -->|雲端交易| Cloud[("Cloud Firestore")]
    Cloud -->|伺服器快照| Sync["syncEvents / replaceCache"]
    Sync -->|按空間更新| DB
    DB -->|Flow| VM
    VM -->|狀態| UI
    Cloud -->|共用紀錄| Board["SpaceBoard"]
    Board --> UI
    DB --> Worker["ExpiryWorker"]
    Cloud --> Worker
    Worker --> Widget["WidgetSnapshot / PantryWidget"]
    Worker --> Alerts["Android 通知"]
```

## 程式入口

| 位置 | 職責 |
| --- | --- |
| [app](app/) | Android 模組、Compose 介面、Room 結構、圖示及商品索引 |
| [app/src/test](app/src/test/) 與 [app/src/androidTest](app/src/androidTest/) | JVM 單元測試與裝置整合測試 |
| [tests](tests/) | Android 測試啟動腳本、Firebase 模擬器及規則測試 |
| [firestore.rules](firestore.rules) 與 [firebase.json](firebase.json) | 雲端存取規則與模擬器設定 |
| [tools](tools/) | 由 Open Food Facts 資料製作條碼索引 |
| [docs](docs/) | 使用手冊、技術文件、體驗指南與截圖 |

## 畫面與生命週期

- **MainActivity、AuthViewModel、GroupsViewModel** 管理登入、訪客狀態與空間選擇。體驗畫面在 CloudSession 內切換，以便離開體驗後保留訪客狀態。
- **ViewModelScope** 為畫面建立獨立的 ViewModelStore。旋轉時保留狀態，離開時取消對應工作。Firestore 監聽透過 callbackFlow 的 awaitClose 或 Compose 的 onDispose 移除。
- **FridgeViewModel、FoodFormViewModel** 分別管理清單與表單。ViewModel 依賴 Repository 介面，測試可注入替代資料來源。

### 精簡模式如何保留原有設定

[Scenes.kt](app/src/main/java/tw/fridgemates/app/Scenes.kt) 將布林值寫入本機 appearance 偏好設定，透過 LocalSimple 分發。切換後 Compose 重新組合，無須切換資料庫或重新登入。

[FridgeScreen.kt](app/src/main/java/tw/fridgemates/app/FridgeScreen.kt) 在精簡模式略過完整版首頁區塊，改用 SimpleFoodRow。點選時展開同一張完整食物卡，沿用相同權限判斷。FoodForm 將照片、圖示與批次入口收合。HomeLayout 儲存的空間配置不被覆寫。

## 儲存、同步與權限

| 模式 | 資料範圍 | 更新方式 |
| --- | --- | --- |
| 訪客 | local | 透過 Room 交易更新 |
| 體驗 | DEMO_SCOPE | 三位模擬成員共用本機範例，與訪客資料隔離 |
| 已登入 | cloud:{uid}:{groupId} | Firestore 交易寫入，伺服器快照刷新該範圍的 Room 清單 |

Room 以 scope 和 id 組成複合主鍵。FoodStore 收到伺服器快照後，在同一筆本機交易中清除並重建該 scope。Firestore SDK 使用記憶體快取。斷網時可保留上次同步的本機清單，雲端交易仍可能失敗，沒有完整的離線寫入佇列。

### 取用、預留與復原

1. **入群**　FirestoreGroupRepository 將邀請憑證與 members 更新放入批次寫入。規則以 getAfter 驗證有邀請碼的空間。
2. **直接取用**　FoodStore.act 在交易內重新讀取食物。applyFoodAction 檢查操作 ID、持有人、分享狀態和庫存，再同步更新 quantity、state 與 history。
3. **核准及預留**　[Cooperation.kt](app/src/main/java/tw/fridgemates/app/Cooperation.kt) 以詢問 ID、作者及時間產生回覆 ID。雲端核准會在同一交易中寫入持有人代扣與回覆。拒絕只寫回覆。整筆預留會關閉共享並記下先前模式。
4. **復原**　PantryOps 只允許本人在五分鐘內復原自己對該食物的最後一筆有效操作。UNDO 追加至事件紀錄，報表計算時抵銷前一筆操作。

群組成員可讀取空間內的食物。個人專用限制取用權，不能用於隱藏照片或品名。雲端寫入仍須通過 Firestore 規則。本機體驗的 Room 和偏好設定分開寫入，沒有跨儲存系統的原子交易。

## 通知與桌面小工具

- **前景**　當前空間的清單與協作紀錄變動會觸發彙整。QuickPantry 監聽其他空間中本人的庫存及指定提醒，短時間內的多次變化會合併處理。
- **背景**　WorkManager 每 15 分鐘排程檢查。ReminderAlarm 在午夜、每日提醒或勿擾結束時安排下一次喚醒。Android 省電與網路條件可能延後執行。
- **資料範圍**　首頁依目前空間計算三天內到期的食物。通知中心使用目前空間與個人提醒天數。登入後的小工具跨空間彙整本人庫存，體驗預覽使用另一份快照。
- **呈現**　PantryWidget 使用 RemoteViews，依尺寸顯示統計、更新時間與最多三筆即期品名。品名預設隱藏。新增、掃描和通知中心入口透過 PendingIntent 傳給 MainActivity。

更多細節請見 [4.5.1 技術實作說明](docs/TECHNICAL_GUIDE.md)，版本差異見[日誌](CHANGELOG.md)。
