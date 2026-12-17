# FridgeMates · 一櫃子的日常

[![下載 Android 測試版](https://img.shields.io/badge/下載_APK-v4.6.0-14604D?style=for-the-badge&logo=android&logoColor=white)](https://github.com/southdog0311/FridgeMates/releases/download/v4.6.0/FridgeMates-4.6.0.apk)
![Android 8.0 以上](https://img.shields.io/badge/Android-8.0%2B-365C50?style=for-the-badge)
[![版本日誌](https://img.shields.io/badge/版本日誌-Changelog-B85615?style=for-the-badge)](CHANGELOG.md)

冰箱裡的鮮奶是誰的？能拿一瓶嗎？下次誰來買？FridgeMates 讓家人、室友和同事在同一份清單裡管理冰箱、食物櫃與零食架，分清楚每筆食物的位置、期限和取用方式。

**[下載 v4.6.0 測試版 APK](https://github.com/southdog0311/FridgeMates/releases/download/v4.6.0/FridgeMates-4.6.0.apk)**　·　[最新發行與校驗碼](https://github.com/southdog0311/FridgeMates/releases/latest)　·　[體驗指南](docs/DEMO.md)　·　[開發與測試](tests/README.md)

## 同一份庫存，兩種看法

| 完整模式 | 精簡模式 | 隨時切換 |
| :---: | :---: | :---: |
| <img src="docs/screenshots/4.6-full.png" width="245" alt="完整首頁的庫存摘要、常用操作和月報"> | <img src="docs/screenshots/4.6-simple.png" width="245" alt="精簡首頁直接列出品名、位置、份數與效期"> | <img src="docs/screenshots/4.6-switch.png" width="245" alt="側邊選單頂端的精簡模式開關"> |
| 看整體庫存、採購與清櫃 | 點選食物再展開操作 | 左上角 ☰ → 精簡模式 |

精簡模式會收起首頁區塊與表單的次要選項。關閉後會恢復原本的首頁排列。選擇保存在本機，不影響夥伴。截圖使用「三樓茶水間」體驗資料。

## 先試一次共同管理

1. **免登入體驗**　在登入頁按「先體驗看看」。以小安的身分找到阿晨的酸種吐司，送出取用詢問。
2. **換個人處理**　按 ☰ →「切換體驗成員」選阿晨，在通知中心同意申請。系統會扣一份，申請者無須再次取用。
3. **建立自己的空間**　離開體驗空間後登入，建立空間並邀請夥伴掃描 QR Code。只想自己記錄時，可用本機訪客模式。

> 共用空間的成員能看到彼此的食物。「個人專用」限制取用權限，品名與照片仍會顯示。訪客清單和體驗資料都留在本機。

## 日常功能

| 想做的事 | 可以使用的功能 |
| --- | --- |
| 記下剛買的食物 | 條碼掃描、批次新增、照片、64 款食物圖示、常用品名與位置 |
| 決定誰可以拿 | 個人專用、自由取用、取用前詢問、公費採購、整筆預留 |
| 協調採購與清櫃 | 採購認領、補貨入庫、每週清櫃、持有人回覆、操作復原與回收桶 |
| 安排先用哪些食材 | 到期篩選、離線智慧菜單、通知中心、桌面小工具、每月用量報告 |
| 調整使用習慣 | 四款場景、深色模式、首頁區塊排序、勿擾時段 |

背景更新受手機省電策略與網路影響。小工具彙整本人在不同空間的食物，首頁顯示當前空間，兩者筆數可能不同。

## 文件與原始碼

| 入口 | 內容 |
| --- | --- |
| [使用說明書](docs/USER_GUIDE.md) · [PDF](docs/FridgeMates-4.5.1-USER.pdf) | 4.5.1 操作流程，4.6.0 新增的精簡模式見本頁上方 |
| [架構與資料流](ARCHITECTURE.md) | 4.6.0 模組關係、資料交易、同步與背景排程 |
| [技術實作說明](docs/TECHNICAL_GUIDE.md) · [PDF](docs/FridgeMates-4.5.1-TECHNICAL.pdf) | 4.5.1 技術基準與實作細節 |
| [開發與測試指南](tests/README.md) | Android Studio 建置、Firebase 設定、規則測試、裝置驗證 |
| [版本日誌](CHANGELOG.md) · [所有標籤](https://github.com/southdog0311/FridgeMates/tags) | 歷代更新、各版原始碼 |

## 商品資料與授權

條碼先查詢本機記住的品名，再查內建的 8,845 筆台灣商品索引，最後連線查詢 Open Food Facts。未收錄的品名可自行補登。離線智慧菜單使用本機規則，不需要 Gemini 金鑰。

商品資料來自 Open Food Facts 貢獻者。資料庫採用 ODbL 1.0，個別內容採用 DbCL 1.0。詳見[資料來源與授權](app/src/main/assets/catalog/LICENSE.txt)、[索引建置程式](tools/build_barcode_catalog.py)及[條碼測試卡](docs/barcode-test.png)。
