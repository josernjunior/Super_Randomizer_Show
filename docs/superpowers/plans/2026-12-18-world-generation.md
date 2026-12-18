# Aba 19 - Geracao do mundo: plano de implementacao

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Opcao 19 que, logo depois de o jogo gerar cada regiao nova da superficie/caverna/caverna profunda, reescreve
chao e objetos bloco a bloco, deterministicamente pela seed, em 4 modos (Caos Total, Caos Respeitoso, Caos Categoria,
So Paredes).

**Architecture:** `WorldGenPools` monta em `postInit` os pools de tiles/objetos (por stringID ordenado) e suas
categorias. `WorldGenRandomizer` tem a decisao pura por bloco (`decide*`, hash de seed + nivel + posicao) e a aplicacao
numa `Region` (`process`), chamada no exit de `SurfaceLevel/CaveLevel/DeepCaveLevel.generateRegion`. Um patch em
`LadderDownObjectEntity.clearAndPlaceLadder` limpa a chegada das escadas. Aba 19 na tela de configuracao.

**Tech Stack:** Java 8 (nivel de linguagem), Necesse 1.4.1, Byte Buddy advice (`@ModMethodPatch`), Gradle wrapper.

**Spec:** `docs/superpowers/specs/2026-12-18-world-generation-design.md`

## Global Constraints

- Java 8 no `src/` (sem `var`, `List.of`, switch expressions, records, text blocks).
- Toda aleatoriedade via `SeedRandom` (seed + string); nunca IDs numericos nem ordem de registro. Pools ordenados por stringID.
- Uma classe de patch por hook em `srs/patches/`, so delegando para `srs/random/WorldGenRandomizer`.
- Texto do jogador (cfg, `/srs`, spoiler) em portugues sem acento; texto da aba via `Lang.t(pt, en)` (pt com acento).
- So niveis `SurfaceLevel`, `CaveLevel`, `DeepCaveLevel`, so no servidor, so regioes geradas agora. Dungeon/Templo: etapa 2, fora.
- Settings: `worldGen` (padrao `false`), `worldGenMode` (`total`|`respectful`|`category`|`walls`, padrao `respectful`),
  `worldGenDensity` (0.0 a 0.9, padrao 0.3, so no `total`).
- Pontos seguros (todos os modos): spawn do mundo, cada escada/entrada gerada e cada mob gerado na regiao, com os 8
  blocos em volta: tile original (dirt `TileRegistry.dirtID` se for liquido), sem objeto em nenhuma camada, exceto a
  propria escada/entrada no centro.
- Bau sorteado: 50% de chance de loot de uma tabela `LootTablePresets.*Chest` escolhida pela seed e posicao.
- Testes: nao ha suite; "teste" = verificacao no `srs test` (`srs/commands/SelfTest.java`) rodada no servidor headless
  (comando em CLAUDE.md, "Testing without a GUI"), sempre com mundo novo (`-world srs_wg_<modo>_<n>`), `pausewhenempty false` antes do `srs test`.

## Review Focus

- Regiao cuja geracao lanca excecao: o jogo preenche com agua e segue; o patch (exit sem `onThrowable`) nao deve rodar.
- Objeto sorteado invalido no tile (ex.: tocha em agua, `isValid` falso): deve virar ar, nunca ficar e quebrar sozinho
  gerando drops em massa. Teste: Task 3, `wg-invalid`.
- Baus do pool caindo em tile liquido: mesmo caso; e loot so aplicado se a ObjectEntity tem inventario. Teste: Task 3, `wg-chest`.
- Descer uma escada para uma regiao nunca vista em Caos Total: chegada jogavel (3x3 sem objeto, sem liquido) e sem
  mensagem "blockingexit". Teste: Task 4.
- Trocar de modo num mundo existente: regioes ja salvas nao mudam (nada roda no load). Teste: Task 3, regiao
  recarregada do disco igual (`wg-reload`).

---

### Task 1: Settings, cfg, `/srs` e README

**Files:**
- Modify: `src/main/java/srs/SRSSettings.java` (campos depois da secao 18; `addSaveData`/`applyLoadData`)
- Modify: `src/main/java/srs/commands/SRSCommand.java` (linha de resumo, como a da pesca na linha ~174)
- Modify: `README.md` (linha da tabela "19", e "18 secoes" -> "19 secoes" na descricao das abas)

**Interfaces:**
- Produces: `public boolean worldGen = false; public String worldGenMode = "respectful"; public float worldGenDensity = 0.3F;`

- [ ] **Step 1: Teste.** Subir o servidor headless com um datadir novo e `stop`. Esperado ANTES: o cfg
  `<datadir>/cfg/mods/josezito.srs.cfg` nao contem `worldGen`.
- [ ] **Step 2: Implementar.** Comentarios do cfg:
  - `worldGen`: `"19 - Mundo: randomiza a geracao das areas novas da superficie e das cavernas"`
  - `worldGenMode`: `"total = caos total, ignora cavernas, entradas, baus e vilas | respectful = caos respeitoso, mantem o desenho do mundo | category = cada bloco vira outro da mesma categoria | walls = so paredes e rochas"`
  - `worldGenDensity`: `"19 - Mundo, so no caos total: chance de cada bloco ter um objeto (0.0 a 0.9)"`
  - `applyLoadData`: densidade limitada a [0, 0.9]; modo desconhecido vira `respectful`.
  - `/srs`: `", mundo " + onOff(s.worldGen) + " (" + s.worldGenMode + ")"`.
- [ ] **Step 3: Verificar.** Mesmo boot: o cfg tem as 3 chaves com os padroes; `srs` no console mostra `mundo desligado (respectful)`.
- [ ] **Step 4: Commit** (`git add` dos 3 arquivos; mensagem "World generation settings (19)").

### Task 2: Pools e categorias (`WorldGenPools`)

**Files:**
- Create: `src/main/java/srs/random/WorldGenPools.java`
- Modify: `src/main/java/srs/random/VisualGroups.java` (tornar `objectGroup(String)` e `tileGroup(String)` `public static`)
- Modify: `src/main/java/srs/SuperRandomizerShow.java` (`WorldGenPools.build()` em `postInit`, depois de `FishingRandomizer.build()`)
- Modify: `src/main/java/srs/commands/SelfTest.java` (bloco "19 - mundo: pools")

**Interfaces:**
- Produces (todos `static`, listas imutaveis ordenadas por stringID):
  - `void build()`; `boolean active()` (= `SRS.settings().worldGen`)
  - `List<GameTile> tiles()`; `List<GameTile> tiles(String category)` com categorias `"liquid"`, `"floor"`, `"terrain"`
  - `List<GameObject> objects()`; `List<GameObject> objects(String category)`; `List<GameObject> walls()` (categorias `walls` + `rocks`)
  - `String tileCategory(GameTile)`; `String objectCategory(GameObject)` (null = fora dos pools)
  - `boolean isProtectedObject(GameObject)` (escadas, entradas, saidas, altares, pedestais: nunca trocados nem sorteados)
  - `boolean isChest(GameObject)`
  - `List<LootTable> chestLoot()`

- [ ] **Step 1: Teste no `SelfTest`** (so com `worldGen` ligado), cada violacao vira `fail(failures, "mundo-pools", new IllegalStateException(<id>))`:
  - nenhum objeto em `objects()` com `isMultiTile()`, `toolType == ToolType.UNBREAKABLE`, `isIncursionExtractionObject`, ou `isProtectedObject`;
  - `ladderdown`, `deepladderdown`, `dungeonentrance`, `templeentrance` nao estao em `objects()` e `isProtectedObject` e true para eles;
  - nenhum tile `emptytile` em `tiles()`; `tiles("liquid")` contem `watertile` e `lavatile`;
  - categorias de objeto `walls`, `rocks`, `plants`, `trees`, `traps`, `signs`, `chests`, `furniture` nao vazias; `chestLoot()` nao vazia;
  - log: `"Mundo: " + tiles().size() + " chaos, " + objects().size() + " objetos, " + chestLoot().size() + " tabelas de bau"`.
- [ ] **Step 2: Rodar** (`worldGen = true` no cfg do datadir). Esperado: nao compila / falha (classe inexistente).
- [ ] **Step 3: Implementar `WorldGenPools`.**
  - Tiles: todo `TileRegistry.getTiles()` exceto id `TileRegistry.emptyID` e stringIDs que casam `.*(empty|void|ascended|deathsdomain|trial|incursion|debug).*`. Categoria: `isLiquid` -> `liquid`; senao `VisualGroups.tileGroup(id)` (`floors` -> `floor`, resto -> `terrain`; `liquids` sem `isLiquid` -> `terrain`).
  - Objetos: todo `ObjectRegistry.getObjects()` com id != 0, `!isMultiTile()`, `toolType != UNBREAKABLE`, `!isIncursionExtractionObject`, `!isProtectedObject`.
  - `isProtectedObject`: nome simples da classe contem `Ladder`, `Entrance` ou `Exit`, ou stringID casa `.*(altar|pedestal|urn|portal|settlementflag|waystone|homestone|teleport).*`.
  - Categoria de objeto, em ordem: `isChest` (stringID casa `.*(chest|storagebox|crate|barrel|coffin)$`) -> `chests`; stringID contem `sign` -> `signs`; `isRock || isOre` -> `rocks`; `isWall` ou `isFence` -> `walls`; `isTree` -> `trees`; `isGrass || isSeed` -> `plants`; senao `VisualGroups.objectGroup(id)`.
  - `chestLoot()`: campos `public static LootTable` de `LootTablePresets` cujo nome termina em `Chest`, ordenados pelo nome do campo, nao nulos (reflexao).
  - Spoiler: secao `"19 - Mundo (modo <modo>)"` com densidade (se `total`), contagem por categoria de tile e de objeto, e as tabelas de bau.
- [ ] **Step 4: Rodar de novo.** Esperado: linha "Mundo: N chaos, M objetos, K tabelas de bau" e "Nenhuma falha encontrada." (ou so falhas antigas conhecidas, ex.: "Could not find loot item" do Chieftain).
- [ ] **Step 5: Commit.**

### Task 3: Decisao por bloco, aplicacao na regiao e os hooks de geracao

**Files:**
- Create: `src/main/java/srs/random/WorldGenRandomizer.java`
- Create: `src/main/java/srs/patches/SurfaceLevelGenerateRegionPatch.java`, `CaveLevelGenerateRegionPatch.java`, `DeepCaveLevelGenerateRegionPatch.java`
- Modify: `src/main/java/srs/commands/SelfTest.java` (bloco "19 - mundo: regiao")

**Interfaces:**
- Consumes: Task 2 inteira.
- Produces:
  - `static long levelKey(Level level)` = `SeedRandom.mix(SRS.seed(), "worldgen:" + level.getIdentifier())`
  - `static long tileHash(long levelKey, int tileX, int tileY, int salt)`; sais `SALT_TILE=1, SALT_HAS_OBJECT=2, SALT_OBJECT=3, SALT_ROTATION=4, SALT_LOOT=5, SALT_LOOT_TABLE=6`
  - `static int decideTile(long levelKey, int tileX, int tileY, GameTile original)` -> tile id
  - `static int decideObject(long levelKey, int tileX, int tileY, GameObject original)` -> object id (0 = ar)
  - `static void process(Level level, Region region)`; `static int processedRegions()`
  - So para o self test: `static boolean debug`; `static Map<Point, int[]> lastOriginals` (bloco -> {tileId, objectId base}); `static Set<Point> lastKept` (blocos seguros ou preservados da ultima regiao)
  - Patches: `@Advice.OnMethodExit` em `generateRegion(Region)` de cada nivel, chamando `WorldGenRandomizer.process(level, region)` (sem `onThrowable`).

- [ ] **Step 1: Teste no `SelfTest`** (so com `worldGen` ligado), no nivel de spawn, regiao em `spawnTile + (3000, 0)` tiles (mundo novo a cada rodada):
  - `wg-region`: antes de carregar, `processedRegions()` = n; `level.regionManager.ensureTileIsLoaded(x, y)`; depois `> n`.
  - `wg-match`: `process` guarda, so enquanto `WorldGenRandomizer.debug` esta ligado pelo self test, os originais da ultima regiao (`lastOriginals`: tile id e objeto base por bloco, e o conjunto de blocos seguros/preservados). Para cada bloco nao seguro e nao preservado: tile atual == `decideTile(key, x, y, tileOriginal)` e objeto base atual == `decideObject(key, x, y, objetoOriginal)` ou 0 quando esse objeto nao passa `isValid`.
  - `wg-deterministic`: `decideTile`/`decideObject` chamados duas vezes para 1000 posicoes dao o mesmo resultado.
  - `wg-multitile`: nenhum bloco da regiao tem objeto multi-bloco pela metade (`getMultiTile(level, x, y)` do mestre cobre o bloco e o mestre existe).
  - `wg-invalid`: todo objeto colocado por `process` passa `isValid(level, 0, x, y)`.
  - `wg-chest`: todo bau colocado por `process` tem ObjectEntity com inventario; entre os baus sorteados, alguns com itens e alguns vazios quando ha >= 10.
  - `wg-safe`: o spawn (`worldEntity.spawnTile`, processado quando o mundo novo foi criado) e os 8 vizinhos: sem objeto em nenhuma camada, tile nao liquido; o mesmo em volta de cada mob da regiao de teste.
  - `wg-mode`: no `walls`, nenhum tile mudou e nenhum bloco cujo objeto original estava fora de `walls()` mudou (contra `lastOriginals`); nos modos que preservam, todo objeto protegido e todo bau original com itens continua igual.
  - `wg-reload`: salvar e descarregar a regiao (`level.regionManager` unload, ver API com `javap`), recarregar, comparar tiles/objetos: iguais.
  - Log: `"Mundo (" + modo + "): " + processedRegions() + " regioes processadas, regiao de teste " + trocadosTile + " chaos e " + trocadosObj + " objetos trocados"`.
- [ ] **Step 2: Rodar.** Esperado: falha (`processedRegions` nao existe / nao muda).
- [ ] **Step 3: Implementar a decisao** (`decide*`, puras, so leem pools e o hash). `tileHash` = splitmix64 de `levelKey ^ (tileX * 0x9E3779B97F4A7C15L) ^ (tileY * 0xC2B2AE3D27D4EB4FL) ^ (salt * 0xD6E8FEB86659FD93L)`; indice = `Math.floorMod(hash, size)`; chance = `(hash >>> 11) * 0x1.0p-53`.
  - `total`: tile qualquer de `tiles()`; objeto: com chance `worldGenDensity` um de `objects()`, senao 0. Ignora o original.
  - `respectful`: original ar -> ar e tile qualquer de `tiles()`; original objeto -> qualquer de `objects()`, tile qualquer de `tiles()` exceto `liquid`.
  - `category`: tile -> qualquer de `tiles(tileCategory(original))`; objeto -> qualquer de `objects(objectCategory(original))`.
  - `walls`: tile mantem; objeto em `walls()` -> qualquer de `walls()`; outro objeto mantem.
  - Limite de tier (todos menos `total`): se o original e `rocks`/`walls`, o candidato precisa de `toolTier <= original.toolTier`; filtrar o pool da categoria por tier antes do indice (cache por tier).
  - Original sem categoria (null) ou `isProtectedObject` ou multi-bloco, fora do `total`: mantem.
- [ ] **Step 4: Implementar `process(level, region)`.** Sai sem nada se `!WorldGenPools.active()`, se `level.isClient()` ou se o nivel nao e `SurfaceLevel`/`CaveLevel`/`DeepCaveLevel`. Ordem:
  1. Ler originais da regiao (tile id e objeto da camada base por bloco; `region.tileLayer.getTileIDByRegion`, `region.objectLayer.getObjectIDByRegion(0, ...)`).
  2. Pontos seguros: spawn (se `level.getIdentifier()` == `worldEntity.spawnLevelIdentifier`), cada bloco com `isProtectedObject`, cada mob de `level.entityManager.mobs.getInRegion(region.regionX, region.regionY)` (`getTileX/getTileY`); cada um com raio 1. Nos modos que preservam, tambem o bau original com inventario nao vazio fica (nao e ponto seguro, so nao muda).
  3. Para cada bloco nao seguro: no `total`, zerar todas as camadas de objeto da regiao (`setObjectByRegion(layer, rx, ry, 0)` para cada camada registrada em `ObjectLayerRegistry`; achar a contagem com `javap`); escrever tile (`setTileByRegion`) e objeto base (`setObjectByRegion(0, ...)`), rotacao `floorMod(tileHash(SALT_ROTATION), 4)` se o objeto gira; se `!obj.isValid(level, 0, x, y)` -> ar.
  4. Pontos seguros: tile liquido -> `TileRegistry.dirtID`; objetos de todas as camadas -> 0, exceto o objeto protegido do centro.
  5. Baus colocados: se `chance(SALT_LOOT) < 0.5`, `chestLoot().get(index(SALT_LOOT_TABLE)).applyToLevel(new GameRandom(tileHash(SALT_LOOT)), 1F, level, x, y)`.
  6. Escritas em regioes vizinhas feitas por presets que atravessam regioes ficam como o jogo gerou (limitacao aceita; documentar no CLAUDE.md na Task 5).
- [ ] **Step 5: Os 3 patches** (cada um um arquivo, `@ModMethodPatch(target = SurfaceLevel.class, name = "generateRegion", arguments = {Region.class})` etc., exit chama `WorldGenRandomizer.process((Level) self, region)` com `@Advice.This`).
- [ ] **Step 6: Rodar** uma vez por modo (`total`, `respectful`, `category`, `walls`), mundo novo em cada. Esperado: linha "Mundo (...)" com regioes > 0 e "Nenhuma falha encontrada."; log do servidor sem `Error generating level`.
- [ ] **Step 7: Determinismo.** Dois boots com a mesma seed do mod e o mesmo nome de mundo apagado entre eles: spoiler identico (fora "Gerado em") e a mesma contagem de trocados na regiao de teste.
- [ ] **Step 8: Commit.**

### Task 4: Chegada das escadas

**Files:**
- Create: `src/main/java/srs/patches/LadderClearAndPlacePatch.java` (exit de `LadderDownObjectEntity.clearAndPlaceLadder(Server, Level, int, int, int, boolean)`, static)
- Modify: `src/main/java/srs/random/WorldGenRandomizer.java` (`static void clearArrival(Server server, Level level, int tileX, int tileY)`)
- Modify: `src/main/java/srs/commands/SelfTest.java`

**Interfaces:**
- Consumes: `WorldGenPools.active()`, `WorldGenPools.isProtectedObject`.
- Produces: `clearArrival` (so com `worldGen` ligado e nivel `SurfaceLevel`/`CaveLevel`/`DeepCaveLevel`): nos 8 vizinhos, objeto de qualquer camada que nao seja ar nem protegido -> 0 com `PacketChangeObject` (como o proprio `clearAndPlaceLadder`); tile liquido -> `level.sendTileChangePacket(server, x, y, TileRegistry.dirtID)`.

- [ ] **Step 1: Teste no `SelfTest`** (`wg-arrival`): numa posicao da regiao de teste da Task 3 com objeto, colocar uma parede e agua nos 8 vizinhos, chamar `LadderDownObjectEntity.clearAndPlaceLadder(server, level, x, y, <id de ladderup>, true)`; esperado: centro = escada, vizinhos sem objeto e sem liquido; `level.preventsLadderPlacement(x, y)` nulo.
- [ ] **Step 2: Rodar.** Esperado: falha `wg-arrival` (paredes nao sao limpas pelo jogo, so grama/rocha).
- [ ] **Step 3: Implementar** o patch e `clearArrival`.
- [ ] **Step 4: Rodar** no modo `total`. Esperado: "Nenhuma falha encontrada."
- [ ] **Step 5: Commit.**

### Task 5: Aba 19, textos e documentacao

**Files:**
- Modify: `src/main/java/srs/ui/SRSConfigForm.java` (secao depois da 18, antes de "Avancado")
- Modify: `CLAUDE.md` (linha 19 na tabela "Where each feature hooks in"; mencionar a etapa 2 e a limitacao dos presets entre regioes)

- [ ] **Step 1: Implementar a secao**, no mesmo estilo da 18:
  - `section(t("19 - Mundo", "19 - World"))`
  - `check(0, t("Randomizar a geração do mundo", "Randomize world generation"), s -> s.worldGen, (s, v) -> s.worldGen = v, null)`
  - `dropdown(1, modeText, modes, s -> s.worldGenMode, (s, v) -> s.worldGenMode = v, () -> edit.worldGen)` com
    `total` = `t("Caos Total (ignora cavernas, entradas, baús e vilas)", "Total Chaos (ignores caves, entrances, chests and villages)")`,
    `respectful` = `t("Caos Respeitoso (mantém o desenho do mundo)", "Respectful Chaos (keeps the world's layout)")`,
    `category` = `t("Caos Categoria (cada bloco vira outro do mesmo tipo)", "Category Chaos (each block becomes another of its kind)")`,
    `walls` = `t("Só Paredes", "Walls Only")`
  - `slider(1, t("Densidade de objetos (só no Caos Total)", "Object density (Total Chaos only)"), 0.0F, 0.9F, 0.05F, PERCENT, s -> s.worldGenDensity, (s, v) -> s.worldGenDensity = v)`
  - `note(1, t("Só vale para áreas ainda não exploradas do mundo. Dungeon e Templo não mudam.", "Only affects areas of the world not explored yet. The dungeon and the temple don't change."))`
- [ ] **Step 2: Verificar compilacao** (`./gradlew buildModJar`) e, no cliente real, a aba 19 aparece com os 4 modos e o slider; salvar grava as 3 chaves no cfg. (A tela so roda no cliente; se nao der para abrir o cliente, registrar como nao verificado.)
- [ ] **Step 3: CLAUDE.md**: linha `| 19 | World generation | WorldGenPools, WorldGenRandomizer | ... |` resumindo hook, modos, pontos seguros, chegada das escadas, baus, limitacao dos presets e etapa 2.
- [ ] **Step 4: Commit.**
