# PvPManager

WorldGuard連携型のPvPアリーナ管理プラグイン for Paper 1.21+

## 概要

複数のPvPセッションを管理し、チーム編成・試合進行・賭け・戦績・地形復元・HP表示をワンストップで提供します。コマンドブロックとの連携にも対応しており、大規模イベントの自動化が可能です。

## 動作要件

| 項目 | バージョン |
|------|-----------|
| Paper | 1.21+ |
| Java | 21+ |
| WorldGuard | 7.0.12+ |
| WorldEdit | 7.3.9+ |
| Vault | 1.7.1+ (任意/賭け機能に必要) |

## インストール

1. `PvPManager-1.0.0.jar` を `plugins/` に配置
2. WorldGuard, WorldEdit がインストール済みであることを確認
3. 賭け機能を使う場合は Vault + 経済プラグイン (EssentialsX等) を導入
4. サーバーを起動

## クイックスタート

```
# 1. セッション作成
/pvp set id arena1

# 2. チーム作成
/pvp group create red arena1
/pvp group create blue arena1

# 3. WorldGuardリージョン紐付け
/pvp area arena1 pvp_region

# 4. リスポーン地点設定 (その場の座標を使用)
/pvp respawn arena1 red
/pvp respawn arena1 blue

# 5. 開始パネル設定 (WorldEditで範囲選択後)
/pvp set panel arena1 red
/pvp set panel arena1 blue

# 6. ロビー設定 (試合終了後の帰還地点)
/pvp set lobby arena1

# 7. モード設定
/pvp mode death arena1        # 最後まで残った方が勝利
/pvp mode 3 arena1            # ライフ3回
/pvp mode durability false arena1  # 耐久値減少なし

# 8. 地形保存 (試合開始時に自動復元)
/pvp restore arena1

# 9. デフォルトセッション設定 (id省略時に使用)
/pvp default arena1
```

プレイヤーがチームに参加してパネルに立つと、5秒カウントダウン後に試合開始です。

## コマンド一覧
 joi
### プレイヤーコマンド

| コマンド | 説明 |
|---------|------|
| `/pvp join <color> [id]` | チームに参加 |
| `/pvp exit [id]` | チームから脱退 |
| `/pvp rate <player> [id]` | プレイヤーの戦績を表示 |
| `/pvp rank [id]` | ランキング表示 |
| `/pvp bet <color> <金額> [id]` | 次の試合に賭ける |
| `/pvp bet cancel` | 賭けをキャンセルして全額返金 |
| `/pvp status [id]` | セッションの状態・チーム・モードを確認 |
| `/pvp toggle` | 敵HP表示を切替 (BossBar / Scoreboard) |
| `/pvp spectate [id]` | 観戦GUIを開く |

### 管理コマンド (OP)

| コマンド | 説明 |
|---------|------|
| `/pvp set id <name>` | セッション作成 |
| `/pvp delete id <name>` | セッション削除 |
| `/pvp list` | セッション一覧 |
| `/pvp default <id>` | デフォルトセッション設定 |

#### チーム管理

| コマンド | 説明 |
|---------|------|
| `/pvp group create <color> <id>` | チーム作成 (TABリスト色分け) |
| `/pvp group delete <color> <id>` | チーム削除 |
| `/pvp group list <id>` | チーム・メンバー一覧 |
| `/pvp mode group <color> <id> [true/false]` | チーム有効化トグル |

#### エリア・パネル設定

| コマンド | 説明 |
|---------|------|
| `/pvp area <id> <region...>` | WorldGuardリージョン紐付け (複数可) |
| `/pvp set panel <id> <color>` | 開始パネル設置 (WE選択範囲) |
| `/pvp set joinpanel <id> <color>` | チーム参加パネル (踏むとjoin) |
| `/pvp set lobby <id>` | ロビー地点設定 |
| `/pvp respawn <id> <color> [time] [x y z]` | リスポーン地点設定 |
| `/pvp restore <id>` | 地形を保存/更新 |

#### モード設定

| コマンド | 説明 |
|---------|------|
| `/pvp mode death <id>` | DEATHモード (最後まで残った方が勝利) |
| `/pvp mode time <id>` ||
| `/pvp mode time <秒数> <id>` | TIMEモード (制限時間を指定) |
| `/pvp mode <ライフ数> <id>` | リスポーン制限設定 |
| `/pvp mode durability <true/false> <id>` | 耐久値減少の有無 |
| `/pvp mode rate <true/false> <id>` | レート・勝率に反映するか |
| `/pvp mode maxplayers <数> <id>` | 1チームの最大人数 |
| `/pvp mode invincibility <秒> <id>` | リスポーン後の無敵時間 (デフォルト3秒) |
| `/pvp mode extrahealth <量> <id>` | 追加体力 (0=通常, 10=ハート5個追加) |

#### 賭け・試合制御

| コマンド | 説明 |
|---------|------|
| `/pvp bet mode <share/odds> <id> [手数料%]` | 賭けモード設定 |
| `/pvp penalty <true/false>` | エリア外ペナルティ (-1ライフ) |
| `/pvp finish <id>` | 試合強制終了 (コマブロOK・権限不要) |

## PvPモード

### DEATH モード
- 設定したライフ数を使い切ったプレイヤーは脱落 (スペクテータモードで観戦)
- 最後に生き残ったチームの勝利
- 脱落時は自動的にスペクテータモードに切り替わり、試合を観戦可能
- 残りライフはActionBarに常時表示: `❤ Lives: 2/3`

### TIME モード
- 制限時間内にキル数が最も多いチームの勝利
- 残り時間はActionBarに表示: `⏱ 2:30`
- 同点の場合は引き分け (賭け金は全額返金)
- デフォルト300秒 (config.ymlで変更可能)

## HP表示

### BossBar モード (デフォルト)
- 相手チームの残りライフ数を割合でBossBarに表示 (例: `RED Lives: 4/6`)
- 複数の相手チームがある場合はチームごとに個別のバーが表示
- チームカラーに対応したバーの色

### Scoreboard モード
- サイドバーに敵チームメンバーのHP一覧を表示
- `/pvp toggle` で切り替え

### TextDisplay
- 全プレイヤーの頭上にHPをハートとして表示 (TextDisplayエンティティ)
- Java版・統合版(Geyser経由)両対応

## リスポーン

- リスポーン地点はコマンド実行者の**足元座標**と**目線方向 (yaw/pitch)** で保存されます
- 座標指定時もプレイヤーの目線方向が使用されます
- PvP中のプレイヤーは死亡後**即時リスポーン**されます (デスクリーンなし)
- リスポーン遅延が設定されている場合、リスポーン後に一時的に移動が凍結されます
- リスポーン後にデフォルト3秒の**無敵時間**が適用されます (`/pvp mode invincibility` で変更可能)

## 追加体力モード

`/pvp mode extrahealth <量> <id>` で試合開始時にプレイヤーの最大HPを増加できます。
- `0` = 通常 (20HP = ハート10個)
- `10` = 追加10HP (合計30HP = ハート15個)
- 試合終了時に自動的に通常HPにリセットされます

## パネルシステム

### 開始パネル
WorldEditで範囲を選択し `/pvp set panel <id> <color>` で設置。有効化されている全チームのメンバーが各自のパネルに立つと5秒カウントダウンが開始され、試合が始まります。カウントダウン中に誰かがパネルから降りるとリセットされます。

### 参加パネル
`/pvp set joinpanel <id> <color>` で設置。プレイヤーがパネルに乗ると自動的にそのチームに参加します。

## 賭けシステム

- Vault経済プラグインが必要
- `/pvp bet <color> <金額>` で賭け配置
- `/pvp bet cancel` で手数料なしの全額返金
- 試合開始と同時にベットがロック
- 試合終了時に配当を自動計算・支払い
- 試合参加者は自チームに賭けることはできません
- 勝利チームにベットがない場合は全員に返金
- オフラインプレイヤーにも正しく配当

### 配当計算
```
配当 = (自分の賭け金 / 勝利チームの合計賭け金) × 全体プール × (1 - 手数料%)
```

## 観戦システム

- `/pvp spectate` でGUIを開き、試合情報を確認して観戦開始
- スペクテータモードでアリーナ内を自由に移動
- リージョン外に出ようとすると自動的にリージョン中心に戻される
- 試合終了時に自動的に元の位置・GameModeに復帰
- 途中参加でもBossBarが表示される

## 再接続

試合中にプレイヤーが切断した場合、60秒以内に再接続すると試合に自動復帰します。切断中の戦績(キル/デス数)は保持されます。

## コマンドブロック対応

以下のコマンドはコマンドブロックから実行可能で、エンティティセレクタ(`@p`, `@a`等)に対応しています:

| コマンド | セレクタ |
|---------|---------|
| `/pvp join <color> <targets> [id]` | `@p`, `@a` 等 |
| `/pvp exit <targets> [id]` | `@p`, `@a` 等 |
| `/pvp rate <targets> [id]` | `@p`, `@a` 等 |
| `/pvp finish <id>` | 権限不要で実行可能 |

## 権限

| 権限 | 説明 | デフォルト |
|------|------|-----------|
| `pvpmanager.use` | 基本コマンド (join, exit, bet等) | 全員 |
| `pvpmanager.admin` | 管理コマンド (set, mode, area等) | OP |
| `pvpmanager.*` | 全権限 | OP |

## config.yml

```yaml
# チャットメッセージの接頭辞
prefix: "<dark_red>[PvP]</dark_red> "

# デフォルトHP表示モード: BOSSBAR or SCOREBOARD
default-display-mode: BOSSBAR

# HP表示の更新間隔 (tick単位, 20=1秒)
hp-update-interval: 10

# パネルカウントダウン秒数
countdown-seconds: 5

# 試合開始時に地形を復元するか
terrain-restore: true

# TIMEモードのデフォルト制限時間 (秒)
time-mode-duration: 300

# リスポーン後の無敵時間 (秒)
default-invincibility-seconds: 3

# 追加体力 (0=通常20HP)
default-extra-health: 0

# 賭け設定
betting:
  enabled: true
  min-bet: 100.0
  max-bet: 10000.0

# メッセージ (MiniMessage形式)
messages:
  match-start: "<gold><bold>MATCH START!</bold></gold>"
  match-end: "<gold>Team <color> wins!</gold>"
  match-draw: "<yellow>DRAW! No winner this time.</yellow>"
  # ... 他のメッセージはconfig.yml参照

# データベース
database:
  file: "data.db"
```

## チームカラー

RED, BLUE, GREEN, YELLOW, PURPLE, WHITE, AQUA, ORANGE, PINK, BLACK

## データベース

SQLiteを使用。`plugins/PvPManager/data.db` に以下のデータを永続化:

- セッション設定
- チーム設定 (パネル位置, リスポーン地点等)
- プレイヤー戦績 (キル, デス, 勝率, ELOレーティング)
- セッション別戦績
- 試合履歴
- 賭け履歴

## ビルド

```bash
./gradlew build
```

JAR出力先: `build/libs/PvPManager-1.0.0.jar`

## ライセンス

MIT
