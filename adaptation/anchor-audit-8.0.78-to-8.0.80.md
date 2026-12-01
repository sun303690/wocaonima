# 锚点审计：8.0.78 → 8.0.80（本 fork）

> 工具链来源：`Johnny520/wcx` 的 `adaptation/tools/`（离线复现 DexKit 匹配语义）。
> 本次把工具链接入本 fork 后，在**真实 APK dex** 上跑全量校验，结论如下。

## 0. 环境与改动

| 项 | 值 |
|---|---|
| 源码根 | `app/src/main/java` |
| 8.0.78 APK | `weixin8078android3160_0x28004e11_arm64.apk`（267 MB，17 dex） |
| 8.0.80 APK | `weixin8080android3220_0x28005030_arm64.apk`（272 MB，18 dex） |
| dex 工作目录 | `/tmp/wx78`、`/tmp/wx80` |

为脱离 wcx 的 `/sandbox/workspace` 硬编码，对工具做了最小改造（不改语义）：

- `extract_props.py`：`ROOT`/输出 → `AUDIT_SRC` / `AUDIT_PROPS`
- `verify_props.py`：dex 目录对 → `AUDIT_DEX/wx78`、`AUDIT_DEX/wx80`；报告 → `AUDIT_REPORT`
- 全部脚本的 `sys.path.insert('/sandbox/workspace')` → 脚本自身目录

本 fork 的 DSL 与 wcx 完全同源（`searchPackages` / `usingEqStrings` / `usingStrings` /
`paramTypes` / `paramCount` / `returnType` / `declaredClass` / `superClass` / `addInvoke` / `modifiers`），
抽取器无需改语法。

## 1. 跑法

```bash
cd adaptation/tools

AUDIT_SRC=$PWD/../../app/src/main/java \
AUDIT_PROPS=/root/workspace/anchor-audit/dex_props.json \
python3 extract_props.py            # → 488 个委托

AUDIT_PROPS=/root/workspace/anchor-audit/dex_props.json \
AUDIT_DEX=/tmp \
AUDIT_REPORT=/root/workspace/anchor-audit/verify_report.json \
python3 verify_props.py             # 每版本约 18s
```

## 2. 总体结果

抽取到 **488** 个委托（Class 109 / Method 351 / Constructor 19 / Field 9），其中
带类级串 38 个、无串（仅签名/包约束）112 个。

| 版本 | OK | WARN | SIG | FAIL | SKIP | 命中方法 |
|---|---:|---:|---:|---:|---:|---:|
| 8.0.78 | **338** | 15 | 12 | **11** | 112 | 76,719 |
| 8.0.80 | **333** | 15 | 12 | **16** | 112 | 77,720 |

**净回归 5 项**（8.0.78 OK → 8.0.80 非 OK），另有 11 项在两个版本上都已 FAIL（历史欠账）。

## 3. 五个回归项（本次要修）

| # | 委托 | 8.0.80 根因 |
|---|---|---|
| 1 | `WeMessageApi:classImportMultiVideo` | 孤儿串：`get video file name, dataString ` 在 8.0.80 已被裁掉（`MicroMsg.GetVideoMetadata` 仍活） |
| 2 | `AutoAddNearbyFriends:methodCreateMenu` | 孤儿串：`NearbyPersonUIC` + `showLiveBottomSheet create menu.` 双死，附近人 UI 整体重构 |
| 3 | `AutoAddNearbyFriends:methodMenuOnClick` | 孤儿串：点号形式类名串 `com.tencent.mm.plugin.nearby.ui.NearbySayHiListUI` 消失，但同类仍有 6 个 `NearbySayHiListUI` 相关串 |
| 4 | `HideContacts:methodFinderLikeDrawerRefresh` | 三串全活但**方法级 AND 不成立**：`FinderLikeDrawerBuilder` 串已不在同一方法内 |
| 5 | `DisableShareScreenshotToast:methodDisplayToast` | 孤儿串：8.0.80 把 `shareTongue*` 4 条日志全裁（78 有 4 条，80 有 0 条） |

### 替代锚点探测结果（在 8.0.80 dex 上实测）

| 候选 | 命中 | 结论 |
|---|---:|---|
| `ImportMultiVideo` = 单串 `MicroMsg.GetVideoMetadata` | 1 方法 / 1 类 | ✅ 可直接用（原双串去掉死串即可） |
| `NearbyMenuOnClick` = `usingStrings("NearbySayHiListUI")` + `name="onMMMenuItemSelected"` | 5 方法 | ⚠️ 需再加包过滤收敛（命中 `plugin.nearby.ui.e1/j1/z0`） |
| `NearbyCreateMenu` = `NearbyPersonFragment` | 1 方法 `<clinit>` | ❌ 误命中，需重找（嫌疑类 `plugin.nearby.ui.l`） |
| `FinderDrawer` = `Finder.DrawerPresenter` + `[refreshData] Cost=` | 2 方法（lambda `call`） | ⚠️ 只能 WARN 级，需 allowMultiple |
| `FinderDrawer` = 单串 `[refreshData] Cost=` | 4 方法（lambda） | ⚠️ 同上 |
| `ScreenShotShare` = 单串 `MicroMsg.ScreenShotShareService` + 包过滤 | 12 方法 | ❌ 原 `displayToast` 已不可按串定位，需按方法名/调用链重找 |

## 4. 十一项历史 FAIL（两版本都失败，非本次回归）

**孤儿串（串已被裁）**：
`AutoAcceptFriendRequests:methodVerifyOkClick`（`MicroMsg.VerifyUserUtil`、`verify ok clicked`）、
`HideContacts:methodMultiTalkOnInvite`、`HideContacts:methodExitMultiTalk`、
`WeMomentsApi:methodRefreshTimeline`（`refreshTimeLine`）

**串存活但方法级 AND 不成立 / 签名漂移**：
`WeServiceApi:classStorageFeatureService`（4/4 活）、
`WeConversationListViewApi:methodLegacyGetView`（2/2 活）、
`SwipeConversationOperations:classConversationAdapter`（2/2 活）、
`HideContacts:methodVoipMpInsertMsg`（2/2 活）、
`WeMomentsContextMenuApi:methodImproveMultiPhotoOnItemSelected` /
`...Register2` / `...Register3`（各 2/2 活）

后一组是典型的「串都在，但分散到不同方法」——与 wcx 台账里 `classConversationStorage`
的根因同型，修法是去掉一多半串、只留唯一命中的那一条。

## 5. 结论与优先级

1. **不是灾难性回归**：488 个委托里 5 项失效（1.0%），核心链路（发消息、群待办、会话列表、
   多模态、语音）全部 OK。wcx 在 8.0.80 上是 128 FAIL / 515，本 fork 的委托密度更低、失效面更小。
2. **微信日志裁剪仍在继续**：本次 5 个回归中 4 个是孤儿串，只有 1 个是结构变化。
   这与 wcx 台账的「每版适配第一步先跑全量校验，不要相信串存在」完全一致。
3. **先修 1、4 两项低成本**（单串/allowMultiple 即可），2、3、5 需要重新找锚点：
   Nearby 与 Screenshot 这两块在 8.0.80 被重构，建议按「方法名 + 包 + 参数表」定位，
   而不是继续赌日志串。
4. 下次升级微信时，直接复用本目录工具：`extract_props.py` → `verify_props.py`，
   再对比 `verify_report.json` 两个版本的 OK 差集即可拿到回归清单。
