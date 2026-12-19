# Mundo (19): modos de troca de biomas, plano de implementacao

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** dois modos novos em `worldGenMode` (`biomes`, `allbiomes`) em que o jogo gera cada area nova como outro
bioma, em vez de trocar blocos depois.

**Architecture:** uma classe pura (`BiomeSwap`) decide pela seed a troca de terreno dos 5 biomas de superficie
(desarranjo) e, em `allbiomes`, a identidade de cada bioma de origem. Na entrada do `generateRegion` de
`SurfaceLevel`/`CaveLevel`/`DeepCaveLevel` liga-se um marcador por thread; com ele ligado, a saida de
`BiomeGeneratorStack.getExpensiveBiomeID`/`getSpreadBiomeID` devolve o bioma de terreno trocado, e o proprio jogo gera
terreno, decoracao e cavernas daquele bioma. Na saida do `generateRegion`, em `allbiomes`, o `biomeLayer` da regiao e
reescrito com a identidade. Os modos de blocos (stages 1-3) ficam desligados nesses modos.

**Tech Stack:** Java 8 (nivel de linguagem), Byte Buddy `@ModMethodPatch`, Necesse 1.4.1.

**Spec:** `docs/superpowers/specs/2026-12-19-biome-swap-design.md`

## Global Constraints

- Java 8 no `src/` (sem `var`, `List.of`, switch expressions, records, text blocks).
- Toda aleatoriedade via `SeedRandom`, chaves `worldgen-biomes` (desarranjo dos 5, sobre IDs de string ordenados) e
  `worldgen-biome-identity:<bioma de origem>`; nunca IDs numericos nem ordem de registro na decisao.
- Os 5 de superficie: `desert`, `forest`, `plains`, `snow`, `swamp`. Conjunto "todos" da identidade: os 5 + `dungeon`,
  `piratevillage`, `temple`, `forestdeepcave`, `snowdeepcave`, `swampdeepcave`, `desertdeepcave`, `slimecave`,
  `graveyard`, `spidercastle`, `crystalhollow`, `scrapyard`, `settlementruins`, `ascendedvoid`, menos a lista fixa
  `EXCLUDED_IDENTITIES` que a Task 3 decide. Nunca: `unknown`, `trialroom`, `deathsdomain`, `sunarena`, `moonarena`.
  A identidade de `forest` (bioma do spawn) so sorteia entre os 5.
- A troca so vale durante o `generateRegion` de `SurfaceLevel`, `CaveLevel` ou `DeepCaveLevel` (classe exata), no
  servidor. `getLazyBiomeID` (planejamento, spawn, presets) nunca e trocado.
- Nos modos de bioma, os modos de blocos nao rodam: `WorldGenRandomizer.process`, `processLevel`, `processIncursion`
  e `clearArrival` ficam inativos; os 4 modos de blocos seguem identicos (mesmas assinaturas `wg`/`wgd`/`wgi`).
- Texto do jogador (cfg, `/srs`, spoiler, logs) em portugues sem acento; a aba via `Lang.t(pt, en)` (pt com acento).
- Uma classe de patch por hook em `srs/patches/`, so delegando.
- Testes: nao ha suite; "teste" = verificacao no `srs test` no servidor headless (CLAUDE.md, "Testing without a GUI"),
  mundo novo criado com o modo ja no cfg, `pausewhenempty false`, datadir de rascunho. Esperado no fim:
  "Nenhuma falha encontrada."
- Branch `biome-swap`; mensagens terminam com `Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>`.

## Review Focus

- Spawn jogavel: em `allbiomes`, a area do spawn do mundo tem identidade de superficie e terreno de superficie.
  Teste: Task 3, `wgb-spawn`.
- Marcador que vaza: uma geracao que lanca excecao nao deixa a troca ligada para o planejamento depois (o
  `getExpensiveBiomeID` fora da geracao devolve o valor do jogo). Teste: Task 3, `wgb-leak`.
- Modos de blocos intactos: com `respectful`, os `wg-*` passam e nenhum bioma e trocado. Teste: Task 3, rodada em
  `respectful`.
- Identidade que quebra a area: cada identidade possivel da tabela de mobs, musica e pesca sem excecao, na superficie e
  na caverna. Teste: Task 3, `wgb-identities`.
- Cfg velho ou modo desconhecido: carrega como `respectful`; `biomes`/`allbiomes` sobrevivem a salvar e carregar.
  Teste: Task 1, Step 5.

---

### Task 1: Settings, aba, `/srs`, README e desligar os modos de blocos nos modos de bioma

**Files:**
- Modify: `src/main/java/srs/SRSSettings.java`, `src/main/java/srs/ui/SRSConfigForm.java`,
  `src/main/java/srs/commands/SRSCommand.java`, `src/main/java/srs/random/WorldGenPools.java`,
  `src/main/java/srs/random/WorldGenRandomizer.java`, `src/main/java/srs/commands/SelfTest.java`, `README.md`

**Interfaces:**
- Produces: em `WorldGenPools`: `static boolean biomeMode()` (`active()` e modo `biomes` ou `allbiomes`),
  `static boolean blockMode()` (`active()` e nao `biomeMode()`); `dungeonsActive()`/`incursionsActive()` passam a
  exigir `blockMode()`. Constantes de modo `BIOMES = "biomes"`, `ALL_BIOMES = "allbiomes"` em `WorldGenPools`.

- [ ] **Step 1:** `SRSSettings`: `applyLoadData` aceita `biomes` e `allbiomes` (modo desconhecido continua virando
  `respectful`); o comentario do cfg ganha `| biomes = troca os biomas da superficie entre si | allbiomes = terreno dos biomas da superficie trocado, mobs/musica/clima de qualquer bioma`.
- [ ] **Step 2:** aba 19: `worldGenModes.put("biomes", t("Troca de Biomas Superficiais (cada bioma da superfície vira outro)", "Surface Biome Swap (each surface biome becomes another)"))` e `worldGenModes.put("allbiomes", t("Troca de Todos os Biomas (terreno da superfície, mobs e música de qualquer bioma)", "All Biome Swap (surface terrain, mobs and music from any biome)"))`; as caixas de Dungeon/Incursoes e o slider de densidade habilitados so com `edit.worldGen` e modo de blocos.
- [ ] **Step 3:** `/srs`: os sufixos ` + Dungeon/Templo` e ` + Incursoes` so aparecem em modo de blocos. README linha 19: os dois modos, que o spawn e as estruturas ficam onde o jogo os planejou, que a floresta do spawn sempre tem identidade da superficie e que as caixas de Dungeon/Incursoes nao valem nesses modos.
- [ ] **Step 4:** gating: `process`, `clearArrival` usam `blockMode()`; `processLevel`/`processIncursion` ja passam por `dungeonsActive`/`incursionsActive`. `SelfTest`: os blocos `wg`/`wgd`/`wgi` (e `mundo-pools` se depender de modo de blocos) so rodam em modo de blocos; em modo de bioma logam `"mundo: modo de biomas, testes de blocos pulados"`.
- [ ] **Step 5:** `./gradlew buildModJar`; boot headless: com `worldGenMode = allbiomes` no cfg, o cfg regravado continua `allbiomes`; com `worldGenMode = xyz`, vira `respectful`; com `respectful` + `worldGen = true` num mundo novo, `srs test` passa com os `wg-*` como antes. 0 `Exception`.
- [ ] **Step 6:** commit.

### Task 2: Decisao pura (`BiomeSwap`), spoiler e testes puros

**Files:**
- Create: `src/main/java/srs/random/BiomeSwap.java`
- Modify: `src/main/java/srs/SuperRandomizerShow.java` (`postInit`, depois de `WorldGenPools.build()`),
  `src/main/java/srs/random/WorldGenPools.java` (spoiler), `src/main/java/srs/commands/SelfTest.java`

**Interfaces:**
- Consumes: Task 1 (`biomeMode()`, `BIOMES`, `ALL_BIOMES`).
- Produces (`BiomeSwap`):
  - `static final List<String> SURFACE` (os 5, ordenados), `static final List<String> ALL_CANDIDATES` (o conjunto
    "todos" da Global Constraints, ordenado), `static final Set<String> EXCLUDED_IDENTITIES` (vazio nesta task).
  - `static Map<String, String> terrainMap(long seed)` (desarranjo dos 5: bijecao sem ponto fixo) e
    `static Map<String, String> identityMap(long seed, String mode)` (`biomes`: igual ao terreno; `allbiomes`: um
    sorteio por origem com chave `worldgen-biome-identity:<origem>`, `forest` so entre `SURFACE`). Puras.
  - `static void build()`: preenche `int[] terrainById` e `int[] identityById` por ID numerico (-1 = nao troca),
    e `int[] originByTerrainId` (inverso do terreno); so quando `biomeMode()`.
  - `static int terrain(int biomeID)`, `static int identityForTerrain(int terrainBiomeID)` (identidade da origem
    cujo terreno e esse; o valor dado se nao for de superficie). Baratos (array).

Desarranjo: embaralhar com `SeedRandom.rng("worldgen-biomes")` e repetir o embaralhamento (mesmo `Random`) ate nao
haver ponto fixo; deterministico porque o `Random` e o mesmo a cada boot.

Spoiler, secao 19, so em modo de bioma: `"Terreno (bioma original -> gerado como): "` + pares ordenados; em
`allbiomes`, `"Identidade (bioma original -> mobs, musica e clima de): "` + pares; e `"Fora da identidade: "` +
`EXCLUDED_IDENTITIES` ordenado.

- [ ] **Step 1: Testes** (`SelfTest`, bloco "19 - mundo: biomas", roda sempre, puro):
  - `wgb-derangement`: para 50 seeds (0..49), `terrainMap` e bijecao sobre `SURFACE` e nenhum `k -> k`.
  - `wgb-identity`: para 50 seeds, `identityMap(seed, "allbiomes")` tem as 5 origens, todo valor em
    `ALL_CANDIDATES` menos `EXCLUDED_IDENTITIES`, `forest` sempre em `SURFACE`; `identityMap(seed, "biomes")` ==
    `terrainMap(seed)`.
  - `wgb-deterministic`: duas chamadas com a mesma seed dao mapas iguais; log
    `"Biomas: terreno " + terrainMap + ", identidade " + identityMap` da seed atual.
- [ ] **Step 2: Rodar.** Esperado: falha de compilacao/`wgb-*`.
- [ ] **Step 3: Implementar** e chamar `BiomeSwap.build()` no `postInit`.
- [ ] **Step 4: Rodar** com `allbiomes`: "Nenhuma falha encontrada."; o spoiler tem as linhas novas; dois boots com
  a mesma seed dao spoilers iguais (fora "Gerado em").
- [ ] **Step 5:** commit.

### Task 3: Troca na geracao, identidade, testes de geracao e CLAUDE.md

**Files:**
- Create: `src/main/java/srs/patches/BiomeGeneratorStackExpensivePatch.java` (exit de
  `BiomeGeneratorStack.getExpensiveBiomeID(int, int)`, `@Advice.Return(readOnly = false) int`),
  `src/main/java/srs/patches/BiomeGeneratorStackSpreadPatch.java` (exit de `getSpreadBiomeID(int, int)`)
- Modify: `SurfaceLevelGenerateRegionPatch`, `CaveLevelGenerateRegionPatch`, `DeepCaveLevelGenerateRegionPatch`
  (enter novo: `BiomeSwap.enterGeneration(level)`; exit passa a `onThrowable = Throwable.class` com
  `@Advice.Thrown Throwable thrown`: sempre `BiomeSwap.exitGeneration(level, region, thrown == null)` e, so se
  `thrown == null`, `WorldGenRandomizer.process(level, region)` como antes), `BiomeSwap.java`, `SelfTest.java`,
  `CLAUDE.md`

**Interfaces:**
- Consumes: Task 2.
- Produces (`BiomeSwap`): `static void enterGeneration(Level level)` (so servidor, so `biomeMode()`, so classe exata
  `SurfaceLevel`/`CaveLevel`/`DeepCaveLevel`: incrementa um contador `ThreadLocal`); `static void exitGeneration(Level
  level, Region region, boolean ok)` (decrementa sempre que o enter incrementou; se `ok` e `allbiomes`, reescreve
  cada bloco da regiao cujo `biomeLayer` e um bioma de superficie com `identityForTerrain`, via
  `region.biomeLayer.setBiomeByRegion`); `static int swapGenerated(int biomeID)` (com contador > 0 devolve
  `terrain(biomeID)`, senao o mesmo valor) usado pelos dois patches novos; `static int generating()` (teste).

Fatos (decompilado): o `generatorStack` e criado no `super.generateRegion`, por isso o marcador e por thread e nao
pelo objeto; nenhum preset grava bioma no `biomeLayer` (so `SettlementRuinsIncursionLevel` e um pacote), entao a
reescrita da identidade nao apaga bioma de preset.

- [ ] **Step 1: Testes** (bloco "19 - mundo: biomas", so em modo de bioma; mundo novo com o modo no cfg):
  - `wgb-regions`: gerar 6 regioes novas da superficie longe do spawn (como `testWorldGen` faz) e 2 da caverna abaixo
    delas; para cada bloco, a origem = `getExpensiveBiomeID` chamado fora da geracao (sem troca) e o `biomeLayer` ==
    `identity(origem)` (`biomes`: == terreno). Log por modo: blocos por origem.
  - `wgb-terrain`: nas regioes de superficie, entre os blocos de terra (nao agua, nao rocha, nao praia segundo o
    `generatorStack`) de cada origem com pelo menos 200 blocos, >= 50% tem o tile de terreno do bioma gerado
    (`getGenerationTerrainTileID`) e <= 10% o do original, quando os dois diferem.
  - `wgb-spawn` (Review Focus): `getLazyBiomeID` no tile de spawn do mundo == `forest`; o `biomeLayer` no spawn e um
    bioma de `SURFACE`.
  - `wgb-leak` (Review Focus): `generating() == 0` fora da geracao; forcar uma excecao dentro de uma geracao de teste
    (flag de teste que faz `exitGeneration` ser chamado com `ok = false` depois do enter) -> `generating() == 0` e
    `getExpensiveBiomeID` fora da geracao igual ao do jogo.
  - `wgb-identities` (Review Focus): para cada bioma em `ALL_CANDIDATES`, `getMobSpawnTable`, `getCritterSpawnTable`,
    a musica (o metodo de musica do `Biome`, conferir o nome) e `getFishingLootTable` num nivel de superficie (o do
    spawn) e num de caverna nao lancam excecao; a tabela de mobs nao e vazia em pelo menos um dos dois. Falha se um
    candidato fora de `EXCLUDED_IDENTITIES` nao passar; os excluidos so sao logados com o motivo (o construtor poe em
    `EXCLUDED_IDENTITIES` quem falhou na primeira rodada).
  - `wgb-mobs`: numa regiao de `allbiomes` cuja identidade nao e de superficie, sortear 20 mobs da tabela daquele
    bloco (`level.getMobSpawnTable`): todos vem da tabela da identidade.
  - `wgb-off`: em modo de blocos, `swapGenerated(x) == x` e `generating()` nunca sobe.
- [ ] **Step 2: Rodar** (`allbiomes`). Esperado: falhas `wgb-regions`/`wgb-terrain`.
- [ ] **Step 3: Implementar** patches e `BiomeSwap`; preencher `EXCLUDED_IDENTITIES` com o que `wgb-identities`
  achar (motivo em comentario).
- [ ] **Step 4: Rodar** em `biomes`, `allbiomes` (mundos novos) e `respectful` (os `wg-*` como antes). Esperado:
  "Nenhuma falha encontrada."; sem `Exception`, `mundo: falha`, `Error generating`. Dois boots com a mesma seed em
  `allbiomes`: spoilers iguais (fora "Gerado em").
- [ ] **Step 5: CLAUDE.md:** linha 19 ganha os modos de bioma (marcador por thread, hooks, identidade reescrita na
  saida, modos de blocos desligados, `getLazyBiomeID` intocado, `EXCLUDED_IDENTITIES`); o item do `srs test` ganha
  os `wgb-*`.
- [ ] **Step 6:** commit.
