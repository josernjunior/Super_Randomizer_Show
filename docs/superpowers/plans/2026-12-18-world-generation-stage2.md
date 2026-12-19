# Mundo (19) etapa 2: Dungeon e Templo, plano de implementacao

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** sortear bloco a bloco a Dungeon e o Templo recem-gerados, com as regras da etapa 1, atras de uma caixa propria.

**Architecture:** um hook na saida de `DungeonLevel.generateLevel()` e outro na saida de `TempleLevel.generateNew(...)`
chamam `WorldGenRandomizer.processLevel(Level)`. Ele calcula centros de anel seguro e blocos preservados para o nivel
inteiro e depois aplica regiao por regiao a mesma logica do `apply` da etapa 1 (refatorado para receber esses dados).

**Tech Stack:** Java 8 (nivel de linguagem), Byte Buddy `@ModMethodPatch`, Necesse 1.4.1.

**Spec:** `docs/superpowers/specs/2026-12-18-world-generation-stage2-design.md` (e a etapa 1:
`docs/superpowers/specs/2026-12-18-world-generation-design.md`).

## Global Constraints

- Java 8 no `src/` (sem `var`, `List.of`, switch expressions, records, text blocks).
- Toda aleatoriedade via `SeedRandom`/`WorldGenRandomizer.tileHash`; nunca IDs numericos nem ordem de registro.
- Uma classe de patch por hook em `srs/patches/`, so delegando para `srs/random/WorldGenRandomizer`.
- Texto do jogador (cfg, `/srs`, spoiler) em portugues sem acento; texto da aba via `Lang.t(pt, en)` (pt com acento).
- Setting `worldGenDungeons` (boolean, padrao `false`); so vale com `worldGen` ligado; usa `worldGenMode` e
  `worldGenDensity`.
- Niveis: `DungeonLevel` exceto `DungeonArenaLevel`; `TempleLevel` de `TempleLevel.generateNew`. Nunca
  `TempleArenaLevel`. So no servidor. Nada roda ao carregar um nivel salvo.
- Preservados: os da etapa 1 mais o santuario do Templo (retangulo 5x6 do `TempleShrinePreset`), em todos os modos.
- Aneis seguros: entradas/saidas (`WorldGenPools.isEntrance`) e mobs colocados pela geracao, calculados no nivel
  inteiro (nunca cortados na borda de regiao).
- Testes: nao ha suite; "teste" = verificacao no `srs test` (`srs/commands/SelfTest.java`) no servidor headless
  (CLAUDE.md, "Testing without a GUI"), mundo novo, `pausewhenempty false`, cfg com `worldGen = true`,
  `worldGenDungeons = true` e o modo antes de criar o mundo. Datadirs de rascunho, nunca o `%APPDATA%\Necesse` real.
- Commits so no branch `world-generation-2`; mensagem termina com `Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>`.

## Review Focus

- Entrar pela primeira vez numa Dungeon com a opcao ligada: a busca do jogo por `dungeonexit`
  (`DungeonEntranceObjectEntity.use`) acha a saida preservada e o jogador chega num 3x3 livre. Teste: Task 2, `wgd-ring`.
- Modos que mantem o desenho: caminho sem objetos da saida ate `dungeonentrance`/`templeentrance`. Teste: Task 2, `wgd-path`.
- Arenas e a opcao desligada: nada processado. Teste: Task 2, `wgd-arena` e `wgd-off`.
- Mesma seed e mesmo identificador: Dungeon identica. Teste: Task 2, `wgd-deterministic`.
- Santuario do Templo intacto em todos os modos. Teste: Task 2, `wgd-shrine`.

---

### Task 1: Setting, aba, `/srs`, README e spoiler

**Files:**
- Modify: `src/main/java/srs/SRSSettings.java`, `src/main/java/srs/commands/SRSCommand.java`,
  `src/main/java/srs/ui/SRSConfigForm.java`, `src/main/java/srs/random/WorldGenPools.java`, `README.md`

**Interfaces:**
- Produces: `SRSSettings.worldGenDungeons` (boolean, padrao `false`); `WorldGenPools.dungeonsActive()` =
  `active() && SRS.settings().worldGenDungeons`.

- [ ] **Step 1:** campo, `addBoolean("worldGenDungeons", ..., "19 - Mundo: tambem sorteia a Dungeon e o Templo novos (mesmo modo e densidade; arenas dos chefes ficam como estao)")` e leitura em `applyLoadData`.
- [ ] **Step 2:** `/srs`: depois de `(modo)` acrescentar `" + Dungeon/Templo"` quando `worldGenDungeons` ligado.
- [ ] **Step 3:** aba 19, logo depois do checkbox `worldGen`: `check(1, t("Também Dungeon e Templo", "Also Dungeon and Temple"), s -> s.worldGenDungeons, (s, v) -> s.worldGenDungeons = v, () -> edit.worldGen)`; a nota da secao passa a ser `t("Só vale para áreas ainda não exploradas do mundo. As arenas dos chefes não mudam.", "Only affects areas of the world not explored yet. Boss arenas don't change.")`.
- [ ] **Step 4:** spoiler (`WorldGenPools`, secao "19 - Mundo"): linha `"Dungeon e Templo: sim"` ou `"Dungeon e Templo: nao"`.
- [ ] **Step 5:** README linha 19: frase "Com `worldGenDungeons` (desligado por padrão), a Dungeon e o Templo novos também são sorteados; as arenas dos chefes ficam como estão."
- [ ] **Step 6:** `./gradlew buildModJar`; boot headless com datadir novo: cfg ganha `worldGenDungeons = false`; spoiler mostra `Dungeon e Templo: nao`.
- [ ] **Step 7:** commit.

### Task 2: Processar o nivel inteiro, hooks, testes e CLAUDE.md

**Files:**
- Create: `src/main/java/srs/patches/DungeonLevelGenerateLevelPatch.java` (exit de `DungeonLevel.generateLevel()`, `@Advice.This`),
  `src/main/java/srs/patches/TempleLevelGenerateNewPatch.java` (exit de `static TempleLevel.generateNew(LevelIdentifier, WorldEntity)`, `@Advice.Return`)
- Modify: `src/main/java/srs/random/WorldGenRandomizer.java`, `src/main/java/srs/commands/SelfTest.java`, `CLAUDE.md`

**Interfaces:**
- Consumes: `WorldGenPools.dungeonsActive()` (Task 1); da etapa 1: `decideTile(levelKey, x, y, GameTile, GameObject)`,
  `decideObject(levelKey, x, y, GameObject)`, `levelKey(Level)`, `isEntrance`, `isProtectedObject`, `debug`,
  `lastOriginals`, `lastKept`, `lastPreserved`, `errors()`.
- Produces: `public static void processLevel(Level level)`; `public static int processedLevels()`.

- [ ] **Step 1: Testes no `SelfTest`** (bloco "19 - mundo: dungeon e templo", so com `worldGenDungeons` ligado; cada
  nivel e criado em memoria com identificador proprio do teste, ex. `new LevelIdentifier("srstest-dungeon" + n)`,
  `new DungeonLevel(id, worldEntity)` e `TempleLevel.generateNew(id, worldEntity)`, sem adicionar ao mundo; `debug`
  ligado durante a criacao):
  - `wgd-processed`: `processedLevels()` cresce 1 por nivel; `errors()` nao cresce.
  - `wgd-match`: todo bloco nao mantido tem tile == `decideTile` e objeto == `decideObject` (ou 0 se invalido), com as
    mesmas tolerancias do `wg-match` da etapa 1.
  - `wgd-ring`: 3x3 em volta de cada objeto `isEntrance` e de cada mob do nivel sem objeto em nenhuma camada (exceto o
    centro) e sem liquido; a `dungeonexit`/`templeexit` existe.
  - `wgd-path` (so respectful, category, walls): BFS 4-vizinhos por blocos sem objeto (camada 0) liga a saida a
    `dungeonentrance`/`templeentrance` (vizinho de um bloco livre conta).
  - `wgd-shrine` (Templo): os 30 blocos do santuario iguais aos originais (`lastOriginals`).
  - `wgd-deterministic`: um segundo nivel com o mesmo identificador da o mesmo snapshot (tile e objetos de todas as camadas).
  - `wgd-arena`: `new DungeonArenaLevel(...)` e `new TempleArenaLevel(...)` nao mudam `processedLevels()`.
  - `wgd-off` (so quando `worldGenDungeons` desligado): criar uma Dungeon nao muda `processedLevels()`.
  - Log: `"Dungeon/Templo (" + modo + "): D chaos e O objetos trocados na dungeon, T e P no templo, assinatura H"`.
- [ ] **Step 2: Rodar** (`total`). Esperado: falha `wgd-processed` (nada processado).
- [ ] **Step 3: Implementar.**
  - `processLevel(level)`: retorna se `!dungeonsActive()`, cliente, `level instanceof DungeonArenaLevel` ou
    `TempleArenaLevel`, ou se nao for `DungeonLevel`/`TempleLevel`. `try/catch` como o `process` da etapa 1 (conta em
    `errors()`, log limitado).
  - Passada 1 no nivel inteiro: centros de anel (objetos `isEntrance` na camada 0 e mobs do `entityManager`) e o
    retangulo do santuario: no Templo, o objeto que e uma pintura epica
    (`PaintingSelectionTable` epic IDs) com `x-2..x+2`, `y-2..y+3` (a pintura fica no (2,2) do preset 5x6); se nao achar, nenhum.
  - Passada 2: para cada regiao do nivel, a logica do `apply` da etapa 1 com esses centros e esse retangulo extra
    (refatorar `apply` para receber centros/preservados extras em vez de duplicar o laco). Sem spawn do mundo.
  - Os dois patches: exit sem `onThrowable`; o da Dungeon ignora `DungeonArenaLevel` (ele sobrescreve
    `generateLevel` sem chamar `super`, mas a checagem fica explicita em `processLevel`).
- [ ] **Step 4: Rodar** nos 4 modos (mundos novos). Esperado: "Nenhuma falha encontrada."; logs sem `Exception`,
  `mundo: falha`, `Error generating`. Um boot com `worldGenDungeons = false` mostra `wgd-off` passando.
- [ ] **Step 5: Determinismo:** dois boots com a mesma seed: spoilers iguais (fora "Gerado em") e mesma assinatura H.
- [ ] **Step 6: CLAUDE.md**, linha 19: frase sobre a etapa 2 (hooks, nivel inteiro, santuario, arenas fora,
  `worldGenDungeons`); tirar "Dungeon/Temple are stage 2".
- [ ] **Step 7:** commit.
