# Mundo (19) etapa 3: Incursoes, plano de implementacao

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** sortear bloco a bloco cada incursao recem-gerada, com as regras das etapas 1 e 2, atras de uma caixa propria.

**Architecture:** um hook na saida de `BiomeMissionIncursionData.getNewIncursionLevel(...)` chama
`WorldGenRandomizer.processIncursion(IncursionLevel, AltarData)`, que reaproveita o corpo do nivel inteiro da etapa 2
(`processLevel`: passada 1 coleta centros e preservados, passada 2 o `apply` por regiao, passada final de margens e
validade), com seus proprios preservados (minerios de extracao, circulo da arena) e sem conserto de caminho.

**Tech Stack:** Java 8 (nivel de linguagem), Byte Buddy `@ModMethodPatch`, Necesse 1.4.1.

**Spec:** `docs/superpowers/specs/2026-12-19-world-generation-stage3-design.md` (e as etapas 1 e 2:
`2026-12-18-world-generation-design.md`, `2026-12-18-world-generation-stage2-design.md`).

## Global Constraints

- Java 8 no `src/` (sem `var`, `List.of`, switch expressions, records, text blocks).
- Toda aleatoriedade via `SeedRandom`/`WorldGenRandomizer.tileHash`; nunca IDs numericos nem ordem de registro.
- Uma classe de patch por hook em `srs/patches/`, so delegando para `srs/random/WorldGenRandomizer`.
- Texto do jogador (cfg, `/srs`, spoiler, logs) em portugues sem acento; texto da aba via `Lang.t(pt, en)` (pt com acento).
- Setting `worldGenIncursions` (boolean, padrao `false`); so vale com `worldGen` ligado; usa `worldGenMode` e
  `worldGenDensity`. Independente de `worldGenDungeons`.
- Niveis: classe exata entre `SlimeCaveIncursionLevel`, `GraveyardIncursionLevel`, `SpiderCastleIncursionLevel`,
  `ForestDeepCaveIncursionLevel`, `ScrapyardIncursionLevel`, `SnowDeepCaveIncursionLevel`,
  `SwampDeepCaveIncursionLevel`, `CrystalHollowIncursionLevel`, `DesertDeepCaveIncursionLevel`,
  `SettlementRuinsIncursionLevel`. Nunca `MoonArenaIncursionLevel`/`SunArenaIncursionLevel`. So no servidor (`!isClient()`).
- Preservados: os da etapa 1; em todos os modos, todo bloco com objeto `isIncursionExtractionObject` (so nas
  incursoes); fora do Caos Total, o circulo de raio 16 (23 com `IncursionPerksRegistry.BIGGER_ARENA` no `AltarData`)
  em volta do portal de volta (`getReturnPortalPosition()`, em pixels -> bloco).
- Aneis seguros: objetos `isEntrance`, o portal de volta e todo mob da geracao, no nivel inteiro. Sem conserto de caminho.
- Etapas 1 e 2 sem mudanca de comportamento (as assinaturas `wg`/`wgd` dos testes nao mudam no mesmo modo).
- Testes: nao ha suite; "teste" = verificacao no `srs test` (`srs/commands/SelfTest.java`) no servidor headless
  (CLAUDE.md, "Testing without a GUI"), mundo novo, `pausewhenempty false`, cfg com `worldGen = true`,
  `worldGenIncursions = true` e o modo antes de criar o mundo. Datadirs de rascunho, nunca o `%APPDATA%\Necesse` real.
- Commits so no branch `world-generation-3`; mensagem termina com `Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>`.

## Review Focus

- Missao de extracao: depois do sorteio, cada minerio de extracao original continua la e a contagem do evento
  (`ExtractionIncursionEvent`, `startObjects`) e > 0. Teste: Task 2, `wgi-extraction`.
- Chegada: o jogador aparece no portal de volta, num 3x3 livre e sem liquido, em todos os modos. Teste: Task 2, `wgi-ring`.
- Arena do chefe fora do Caos Total: o circulo igual ao gerado. Teste: Task 2, `wgi-arena`.
- Lua/Sol e a opcao desligada: nada processado. Teste: Task 2, `wgi-excluded` e `wgi-off`.
- Mesma incursao (mesmo identificador e mesmos dados): mesmo nivel. Teste: Task 2, `wgi-deterministic`.

---

### Task 1: Setting, aba, `/srs`, README e spoiler

**Files:**
- Modify: `src/main/java/srs/SRSSettings.java`, `src/main/java/srs/commands/SRSCommand.java`,
  `src/main/java/srs/ui/SRSConfigForm.java`, `src/main/java/srs/random/WorldGenPools.java`, `README.md`

**Interfaces:**
- Produces: `SRSSettings.worldGenIncursions` (boolean, padrao `false`); `WorldGenPools.incursionsActive()` =
  `active() && SRS.settings().worldGenIncursions`.

- [ ] **Step 1:** campo logo depois de `worldGenDungeons`, `addBoolean("worldGenIncursions", ..., "19 - Mundo: tambem sorteia as incursoes novas (mesmo modo e densidade; minerios da extracao e arena do chefe ficam; Lua e Sol ficam como estao)")` e leitura em `applyLoadData` (padrao `false` para cfg antiga).
- [ ] **Step 2:** `/srs` (`SRSCommand.java:175`): depois do sufixo da Dungeon, `(s.worldGen && s.worldGenIncursions ? " + Incursoes" : "")`.
- [ ] **Step 3:** aba 19, logo depois do checkbox da Dungeon: `check(1, t("Também Incursões", "Also Incursions"), s -> s.worldGenIncursions, (s, v) -> s.worldGenIncursions = v, () -> edit.worldGen);`. A nota da secao passa a ser `t("Só vale para áreas ainda não exploradas do mundo e para incursões abertas depois. As arenas dos chefes não mudam.", "Only affects areas of the world not explored yet and incursions opened afterwards. Boss arenas don't change.")`.
- [ ] **Step 4:** spoiler (`WorldGenPools`, logo depois de `"Dungeon e Templo: ..."`): `"Incursoes: sim"` ou `"Incursoes: nao"`.
- [ ] **Step 5:** README linha 19: acrescentar `worldGenIncursions` na coluna das chaves e, no fim, a frase "Com `worldGenIncursions` (desligado por padrão), as incursões abertas depois também são sorteadas; os minérios da missão de extração e a arena do chefe ficam, e as arenas da Lua e do Sol não mudam."
- [ ] **Step 6:** `./gradlew buildModJar`; boot headless com datadir novo: cfg ganha `worldGenIncursions = false`; spoiler mostra `Incursoes: nao`; 0 `Exception` no log.
- [ ] **Step 7:** commit.

### Task 2: Hook, processar a incursao, testes e CLAUDE.md

**Files:**
- Create: `src/main/java/srs/patches/BiomeMissionIncursionDataGetNewIncursionLevelPatch.java` (exit de
  `BiomeMissionIncursionData.getNewIncursionLevel(FallenAltarObjectEntity, LevelIdentifier, Server, WorldEntity, AltarData)`,
  `@Advice.Return IncursionLevel`, `@Advice.Argument(4) AltarData`, sem `onThrowable`)
- Modify: `src/main/java/srs/random/WorldGenRandomizer.java`, `src/main/java/srs/commands/SelfTest.java`, `CLAUDE.md`

**Interfaces:**
- Consumes: `WorldGenPools.incursionsActive()` (Task 1); das etapas 1/2: `processLevel` (corpo do nivel inteiro),
  `apply(level, region, centres, keep, preservedOut)`, `capture`/`Snapshot`, `dropInvalid`, `levelKey`, `isEntrance`,
  `debug`, `lastOriginals`, `lastKept`, `lastPreserved`, `lastInvalidated`, `errors()`, `failed(...)`.
- Produces: `public static void processIncursion(IncursionLevel level, AltarData altarData)`;
  `public static int processedIncursions()`; constantes `INCURSION_ARENA_RADIUS = 16`, `INCURSION_ARENA_RADIUS_BIG = 23`.

- [ ] **Step 1: Testes no `SelfTest`** (bloco novo "19 - mundo: incursoes", roda sempre que `worldGen` esta ligado:
  `wgi-off` quando `worldGenIncursions` esta desligado, os outros quando ligado). Cada incursao e gerada em memoria
  pelo caminho do hook (`new BiomeExtractionIncursionData(...)` ou outra missao `.getNewIncursionLevel(...)`), com
  identificador do teste (`srstest-incursao-<bioma><n>`), nunca adicionada ao `levelManager` nem salva, `dispose()` no
  `finally`; `debug` ligado durante a criacao. Biomas: os 10 da lista; a Ruinas de Assentamento precisa de um
  `FallenAltarObjectEntity` (copia `altar.getLevel()`): se nao der para testa-la sem tocar no mundo, log
  `"ruinas de assentamento puladas (precisa de altar)"`, nao falha. Pelo menos uma incursao com
  `BiomeExtractionIncursionData` e uma com `BiomeHuntIncursionData`.
  - `wgi-processed`: `processedIncursions()` cresce 1 por nivel; `errors()` nao cresce.
  - `wgi-match`: todo bloco nao mantido tem tile == `decideTile` e objeto == `decideObject` (ou 0 se invalido), com as
    tolerancias do `wgd-match`.
  - `wgi-invalid`: nenhum objeto nao preservado da camada 0 invalido.
  - `wgi-ring`: 3x3 em volta do portal de volta, de cada mob e de cada `isEntrance` sem objeto (exceto o centro) e sem liquido.
  - `wgi-extraction`: todo bloco que tinha objeto `isIncursionExtractionObject` no original o mantem (mesmo objeto);
    na incursao de extracao o evento da missao conta > 0 objetos (todos os modos, inclusive `total`).
  - `wgi-arena` (fora de `total`): todo bloco a ate o raio do portal igual ao original (tile e todas as camadas).
  - `wgi-deterministic`: o mesmo identificador com os mesmos dados (mesmo `uniqueID`) da o mesmo snapshot.
  - `wgi-excluded`: gerar Lua e Sol nao muda `processedIncursions()`; chamar `processIncursion` direto nelas tambem nao.
  - `wgi-off`: com `worldGenIncursions` desligado, gerar uma incursao nao muda `processedIncursions()`.
  - Log: `"Incursoes (" + modo + "): N niveis, T chaos e O objetos trocados, E minerios de extracao mantidos, assinatura H"`
    e uma linha `mundo: nivel <id> processado em N ms` por nivel (a da etapa 2 serve).
- [ ] **Step 2: Rodar** (`respectful`). Esperado: falha `wgi-processed` (nada processado).
- [ ] **Step 3: Implementar.**
  - `processIncursion(level, altarData)`: retorna se `!incursionsActive()`, `level == null`, `level.isClient()` ou a
    classe nao for exatamente uma das 10. Mesmo `try/catch` + `failed(...)`.
  - Reaproveitar o corpo de `processLevel` (extrair o miolo comum para um metodo privado parametrizado: centros, mascara
    de preservados, se conserta caminho) em vez de copiar o laco. A etapa 2 continua identica.
  - Passada 1 da incursao: centros = `isEntrance` da camada 0 + todos os mobs (o portal de volta e um mob) +
    `getReturnPortalPosition()` em bloco; preservados = blocos com objeto `isIncursionExtractionObject` em qualquer
    camada e, fora de `total`, o circulo em volta do portal (raio pela vantagem `BIGGER_ARENA` do `altarData`; se
    `altarData` for null, raio 16). Se a lista de retangulos ficar grande, trocar por mascara booleana do nivel (o
    custo por nivel deve ficar perto do da etapa 2: centenas de ms).
  - Sem `repairPaths`.
  - Patch: exit, `@Advice.Return IncursionLevel level`, `@Advice.Argument(4) AltarData altarData`, so delega.
- [ ] **Step 4: Rodar** nos 4 modos (mundos novos). Esperado: "Nenhuma falha encontrada."; logs sem `Exception`,
  `mundo: falha`, `Error generating`; as linhas `wg`/`wgd` dos testes das etapas 1/2 continuam sem falha. Um boot com
  `worldGenIncursions = false` mostra `wgi-off` passando.
- [ ] **Step 5: Determinismo:** dois boots com a mesma seed: spoilers iguais (fora "Gerado em") e mesma assinatura H.
- [ ] **Step 6: CLAUDE.md:** linha 19 ganha a etapa 3 (hook, classes, preservados, arena, Lua/Sol fora,
  `worldGenIncursions`, o que roda depois do hook fica como o jogo poe); o item do `srs test` ganha os `wgi-*`.
- [ ] **Step 7:** commit.
