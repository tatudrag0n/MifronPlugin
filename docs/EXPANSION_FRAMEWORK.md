# 無限に増やせる3枠組み（2026-12-30）

設計主軸（本人明示）: ユーザーの考える余地が主軸。独自エンチャント・
高度クラフト・クエストは無限に増やせる要素で、独自鉱石・独自素材は
それらを広げる材料。初期コンテンツは各10件。

高度クラフト新規6件は仮定義（provisional: true）であり正史ではない。
独自エンチャントは「全部俺が考える」（2026-12-30 本人指示）のため、
仮定義9種を削除し、本人が認めた不滅・吸血・精錬・溶岩渡り・跳躍の5種のみを残している。
差し替え・追加は YAML 編集だけで済む。

## 1. 独自エンチャント（custom-enchants.yml）

- 定義追記で増やせる: name / description / max-level / targets /
  effect.type / effect.per-level / obtain / provisional
- 実装済み効果種別: mining_speed, ore_highlight, smelt_drops,
  durability_save, move_speed, lifesteal, shockwave, water_breathing,
  fall_reduce, xp_boost
- 付与: エンチャント本をメインハンド、対象をオフハンドで右クリック。
  アイテムの PDC `custom_enchants` に `id:level,...` で保存し、
  lore に ✦名前 Lv を表示する
- コマンド: `/mf enchant list`、`/mf enchant propose ...`（提案）、
  管理者 `/mf enchant give <id> [level]`、`/mf enchant reload`
- 未接続: 本の入手経路の自動化（obtain はメモのみ）。クラフト材料・
  クエスト報酬への接続は本判定後に行う
- 現在の定義は5種のみ。仮定義9種（掘削強化・鉱脈探知・溶鉱・補強・
  俊足・衝撃・潜水・緩衝・学習）は2026-12-30に削除済み
- 吸血（本人承認済み「吸血はあり」、provisional 維持）: 与ダメージの一部を回復
- 精錬（本人決定、provisional 維持）: 掘った鉱石を自動で精錬。バニラ原石
  （鉄・金・銅）をドロップ時点でインゴットへ変換。独自鉱石は Nexus 側の
  識別仕様が未確定のため現時点では対象外
- 溶岩渡り（本人決定、provisional 維持）: ブーツ。足元とその1つ下の溶岩を
  一時的に黒曜石へ変えて歩ける（約5秒後に溶岩へ戻る）。燃えた分は消火。
  落下で溶岩へ突っ込んだ場合は変換が間に合わずダメージを受けることがある
- 跳躍（本人決定、provisional 維持）: ブーツ。ジャンプ力上昇
  （JUMP_BOOST、レベルごとに増幅+1、最大Lv3。上昇量は仮置きで設定値）
- 不滅（本人決定）: 素材として使っても消費されない。代償として
  スタックできない（付与時に最大スタック数1、スタック状態では付与拒否）。
  対象は通常クラフトと特殊クラフトの両方（CraftItemEvent で材料返却）

## 2. 高度クラフト（special-crafts.yml）

- 定義追記で増やせる: name / material / amount / lore / item-model /
  recipe（shape+keys または shapeless+ingredients）/ provisional
- 材料トークン: バニラは Material 名小文字、独自素材は `custom:<id>`。
  独自素材の照合は PDC 文字列値・表示名・`custom-material-aliases` の
  別名で行う。MifronNexus 側の識別仕様が確定したら別名を実物に合わせる
  （現状の別名は仮置きで、実アイテムでの照合は未検証）
- 既存4件は現行品を設定駆動へ移行。新規仮6件で用途なし鉱石4種
  （錫・亜鉛・鉛・白金）を材料に接続し、合計10件
- 完成品の識別 PDC `special_craft` と既存ハンドラは従来どおり

## 3. クエスト初期10件

リポジトリ同梱 quests.yml は39件（サーバー実働はサイト同期等を含め46件と
記録）。依存先が専用ワールド・イベント・審査でなく、既存の進捗キーで
成立するものから初期10件を固定する:

| ID | 名前 | 種別 | progress-key | 必要数 |
|---|---|---|---|---|
| D01 | 今日の採掘 | デイリー | mining_blocks | 300 |
| D02 | 今日の建築 | デイリー | building_blocks | 200 |
| D03 | 小規模討伐 | デイリー | hostile_kills | 30 |
| D04 | 農作業日和 | デイリー | life_actions | 150 |
| D05 | 商売の一歩 | デイリー | trades | 3 |
| D06 | 軽い探索 | デイリー | exploration_chunks | 20 |
| D09 | 釣りと収集 | デイリー | fishing_collecting | 20 |
| W01 | 週間採掘計画 | ウィークリー | mining_blocks | 3000 |
| W03 | 討伐遠征 | ウィークリー | hostile_kills | 300 |
| W07 | 探索遠征 | ウィークリー | exploration_chunks | 150 |

- 除外理由: スペシャルは専用ワールド（babel_tower 等）・イベント・審査
  依存が多く実在未確認。D10/W10/M10 は完全達成系で単体では成立しない。
  マンスリーは初期10件には重い
- コード・設定上の成立: 定義・進捗キー・報酬は quests.yml と
  QuestService / QuestProgressListener に存在する
- 未実施: 実プレイヤーでの受注・完了・報酬受け取りの通し検証

## 4. 提案・投票の接続

- エンチャント提案種別を追加: `/mf enchant propose <名前> <効果種別>
  <対象> <最大Lv> <説明>` → proposals.yml pending（type: enchant）
- 投票と承認の接続: 通常承認 `/mf proposal approve <id>` は投票数が
  config `proposals.vote-threshold`（既定3票）以上でないと承認できない。
  `forceapprove` は従来どおり投票数を問わず、強制承認として記録される
- 承認時の反映: type=enchant は custom-enchants.yml へ定義を書き込み、
  その場で再読み込みする（quest と同じ方式）
- 入口案内: 案内本（v4）にエンチャント・高度クラフト・提案・投票の
  ページを追加。コマンドヘルプとタブ補完にも enchant を追加

### サイト側種別不整合の修正案（公開は本人の承認後）

サイト由来提案が承認不能だった原因は種別名の不一致。ゲーム内が受け付ける
type は次のとおりで、サイト側はこの表記に合わせる:

| ゲーム内 type | 受け付ける別名 | 反映先 |
|---|---|---|
| quest | （なし） | quests.yml |
| enchant | enchantment / custom_enchant / custom_enchantment | custom-enchants.yml |
| title | （なし） | config.yml titles |
| custom_item | customitem / item | config.yml custom-items |
| shop_item | shopitem | 廃止（承認不可） |

- サイト側の提案フォーム種別を上記 type 値に統一する
- enchant 提案は name / description / targets / effect-type / max-level を
  proposals.yml の pending エントリに書く形に合わせる
- テスト提案2件の削除は本人の承認後に行う（このブランチでは触らない）
