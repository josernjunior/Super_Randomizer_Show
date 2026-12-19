# Mundo (19): `allbiomes` leve, plano de implementacao

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** em `allbiomes`, os blocos gravam o bioma do terreno (como em `biomes`); o bioma sorteado ("identidade") so
vale para o clima por bloco (chuva e vento, no cliente) e para as salas de bau e ruinas das cavernas (presets de uma
area nova, no servidor).

**Architecture:** a geracao de `allbiomes` passa a ser identica a de `biomes` (sai toda a regravacao de identidade, o
circulo do spawn e a regra de identidades obrigatorias). A identidade vira uma tabela pura por ID de terreno
(`identityForTerrain`), igual no cliente e no servidor. Um gancho na saida de `Level.getBiome(int, int)` troca o
resultado pela identidade so dentro de um contexto por thread, ligado por ganchos finos em tres lugares: os presets de
uma area nova, o vento por bloco e o laco que desenha cada faixa de chuva.

**Tech Stack:** Java 8 (nivel de linguagem), Byte Buddy `@ModMethodPatch`, Necesse 1.4.1.

**Spec:** `docs/superpowers/specs/2026-12-19-biome-swap-design.md` (secao "Revisao 2: `allbiomes` leve", que substitui
as regras de identidade gravada do resto do documento).

## Global Constraints

- Java 8 no `src/` (sem `var`, `List.of`, switch expressions, records, text blocks).
- Sorteio so via `SeedRandom`; terreno com a chave `worldgen-biomes` (inalterado); identidade com
  `worldgen-biome-identity:<origem>`, uma por origem, livre entre `ALL_CANDIDATES` menos `EXCLUDED_IDENTITIES` (sem
  restricao da floresta, sem identidades obrigatorias, sem sufixo `#n`).
- `biomes` continua identico (mesmo terreno, mesmo spoiler de terreno). Os 4 modos de blocos continuam identicos.
- Gancho em `Level.getBiome(int, int)`: com `allbiomes` desligado, so a leitura de um campo estatico `boolean`; ligado,
  troca so dentro do contexto por thread. Nunca troca para mobs, musica, pesca, caixas/vasos, itens de chefe, diario.
- Contextos: (1) `WorldEntity.runPresetGenerationInRegion` de uma area nova (servidor), so no mesmo nivel de geracao em
  que os presets comecaram (uma area que um preset manda gerar, `ensureRegionsAreGenerated`, gera sem contexto);
  (2) `WeatherLevelLayer.tickTileEffects` (vento por bloco); (3) o metodo sintetico (lambda) de `LevelDrawUtils` que
  percorre uma faixa de chuva chamando `level.getBiome` e `canRain`/`getRainTexture`/`getRainColor` (roda num pool de
  threads, por isso o contexto entra no proprio lambda). Entrada e saida sempre pareadas (`onThrowable`).
- Texto do jogador (cfg, `/srs`, spoiler, logs) em portugues sem acento; README em portugues com acento.
- Uma classe de patch por hook em `srs/patches/`, so delegando.
- Testes: `srs test` no servidor headless (CLAUDE.md, "Testing without a GUI"), mundo novo com o modo ja no cfg,
  `pausewhenempty false`, datadir de rascunho. Esperado: "Nenhuma falha encontrada."
- Branch `biome-identity-light`; mensagens terminam com `Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>`.

## Review Focus

- Mobs, musica e itens de chefe em `allbiomes` seguem o terreno: o bioma gravado em todo bloco gerado e o terreno, e
  `level.getBiome` fora de contexto devolve o terreno. Teste: Task 1, `wgb-regions`; Task 2, `wgb-context`.
- Contexto que vaza: depois de um preset que lanca excecao ou de uma geracao aninhada, `getBiome` volta ao terreno.
  Teste: Task 2, `wgb-context`.
- Geracao aninhada dentro dos presets nao le identidade (a area gerada por `ensureRegionsAreGenerated` grava terreno e
  e gerada como terreno). Teste: Task 2, `wgb-presets`.
- Identidade que quebra clima ou sala de bau: cada candidata passa por `canRain`, `getRainColor`, `getWindModifier`,
  `getNewCaveChestRoomPreset`, `getNewDeepCaveChestRoomPreset`, `getNewCaveRuinsPreset`, `getNewDeepCaveRuinsPreset`
  sem excecao. Teste: Task 2, `wgb-identities`.
- Mesma seed, mesmo mundo; dois boots iguais. Teste: Task 2, Step 4.

---

### Task 1: `allbiomes` grava o terreno; sorteio livre; tirar regravacao, circulo e regra obrigatoria

**Files:**
- Modify: `src/main/java/srs/random/BiomeSwap.java`, `src/main/java/srs/patches/WorldEntityRunPresetGenerationPatch.java`
  (pode ficar sem efeito nesta task; a Task 2 o reaproveita), `src/main/java/srs/commands/SelfTest.java`, `README.md`,
  `CLAUDE.md`

**Interfaces:**
- Produces (`BiomeSwap`): `identityMap(long seed, String mode)` (`biomes`: == terreno; `allbiomes`: livre, uma chave
  por origem); `identityForTerrain(int terrainBiomeID)` inalterado na assinatura (tabela pura); campo
  `static volatile boolean identityOn` (true so com `allbiomes` ativo, ligado no `build()`).
- Removidos: `REQUIRED_IDENTITIES`, `identityAttempts`, `drawIdentities` com tentativas, `rewriteIdentity`,
  `SPAWN_SURFACE_RADIUS`, `spawnAreaCentre`, `inSpawnArea`, `hasFoundSpawn` e a reescrita em `exitGeneration`/
  `presetsStarting` (o contador de geracao e a troca do terreno ficam).

- [ ] **Step 1: Testes** (ajustar o bloco "19 - mundo: biomas"):
  - `wgb-identity` (50 seeds): `allbiomes` tem as 5 origens, todo valor em `ALL_CANDIDATES` menos
    `EXCLUDED_IDENTITIES`; `biomes` == `terrainMap`. (Sai a exigencia de desert/snow/swamp e da floresta.)
  - `wgb-regions`: nos dois modos, todo bloco gerado (superficie, caverna, caverna profunda) grava `terrain(origem)`.
  - `wgb-spawn`: o bloco do spawn grava um bioma de `SURFACE` (sem circulo).
  - `wgb-mobs`: numa area de `allbiomes`, 20 mobs sorteados de `level.getMobSpawnTable` vem da tabela do bioma de
    terreno.
  - `wgb-presets` desta versao sai (a Task 2 cria a nova).
- [ ] **Step 2: Rodar** (`allbiomes`, mundo novo). Esperado: falha `wgb-regions` (ainda grava identidade).
- [ ] **Step 3: Implementar.** Spoiler: a linha de identidade passa a `"Clima e salas de bau (bioma original -> de): "`;
  a linha `"Fora da identidade: "` continua.
- [ ] **Step 4: Rodar** `allbiomes` e `biomes` (mundos novos) e `respectful`: "Nenhuma falha encontrada."; dois boots
  `allbiomes` com a mesma seed: spoilers iguais (fora "Gerado em").
- [ ] **Step 5:** README linha 19 e CLAUDE.md linha 19: `allbiomes` grava o terreno; o bioma sorteado so vale para
  clima e salas de bau/ruinas (Task 2 detalha); tirar o circulo, a regra obrigatoria e a lista de limites (diario,
  pesca, colonos) que nao se aplicam mais.
- [ ] **Step 6:** commit.

### Task 2: Contexto de identidade (presets, vento, chuva), gancho em `getBiome`, testes e docs

**Files:**
- Create: `src/main/java/srs/patches/LevelGetBiomePatch.java` (exit de `Level.getBiome(int, int)`,
  `@Advice.Return(readOnly = false) Biome`), `src/main/java/srs/patches/WeatherTickTileEffectsPatch.java` (enter/exit
  de `WeatherLevelLayer.tickTileEffects`, conferir a assinatura com `javap -p`), `src/main/java/srs/patches/RainRowPatch.java`
  (enter/exit do lambda sintetico de `LevelDrawUtils` que percorre uma faixa de chuva: achar o nome com
  `javap -p -c -cp <Necesse.jar> necesse.gfx.drawables.LevelDrawUtils`, o que chama `Level.getBiome` e `Biome.canRain`;
  se `@ModMethodPatch` nao conseguir mirar um metodo sintetico, reportar BLOCKED com o que tentou)
- Modify: `WorldEntityRunPresetGenerationPatch` (enter e exit com `onThrowable`), `BiomeSwap.java`, `SelfTest.java`,
  `CLAUDE.md`, `README.md`

**Interfaces:**
- Consumes: Task 1 (`identityOn`, `identityForTerrain`).
- Produces (`BiomeSwap`): `enterIdentityContext()` / `exitIdentityContext()` (contador por thread; o de presets so
  liga se `generating() > 0` e guarda a profundidade de geracao; `getBiome` so troca se a profundidade atual for a
  guardada); `static Biome identityBiome(Level level, Biome terrain)` (chamado pelo patch so quando `identityOn`;
  devolve o terreno fora de contexto ou fora de `SurfaceLevel`/`CaveLevel`/`DeepCaveLevel` exatos).

- [ ] **Step 1: Testes:**
  - `wgb-context` (Review Focus): num nivel de teste com area gerada em `allbiomes`, `level.getBiome(x, y)` fora de
    contexto == terreno; dentro de `enter/exitIdentityContext` == identidade daquele terreno; depois de um `exit` por
    excecao (try/finally no teste) volta ao terreno; com `identityOn` falso, sempre terreno.
  - `wgb-presets` (Review Focus): durante os presets de uma area nova (sonda como a `presetProbe` atual),
    `level.getBiome(centro)` == identidade; uma area gerada dentro dos presets (`ensureRegionsAreGenerated`) grava
    terreno; ao fim, fora de contexto, terreno.
  - `wgb-identities` (Review Focus): para cada candidata, `canRain`, `getRainColor`, `getWindModifier` num nivel de
    superficie e `getNew{Cave,DeepCave}ChestRoomPreset` / `getNew{Cave,DeepCave}RuinsPreset` com um `GameRandom`
    fixo nao lancam excecao. Quem falhar entra em `EXCLUDED_IDENTITIES` (motivo em comentario); o teste falha se uma
    candidata fora da lista falhar. (`getRainTexture` precisa de textura: so no cliente, fica fora.)
- [ ] **Step 2: Rodar.** Esperado: falhas `wgb-context`/`wgb-presets`.
- [ ] **Step 3: Implementar.** `identityOn` lido primeiro no patch (caminho rapido); a tabela por ID numerico ja existe.
- [ ] **Step 4: Rodar** `allbiomes`, `biomes`, `respectful` (mundos novos): "Nenhuma falha encontrada."; sem
  `Exception`/`mundo: falha`/`Error generating`; dois boots `allbiomes` com a mesma seed: spoilers iguais.
- [ ] **Step 5:** CLAUDE.md linha 19 (o gancho de `getBiome`, os tres contextos, o lambda da chuva e como achar o nome
  dele depois de uma atualizacao do jogo, o caminho rapido) e o item do `srs test` (`wgb-context`, `wgb-presets`,
  `wgb-identities`); README linha 19 (clima e salas de bau/ruinas vem do bioma sorteado). Avisar no relatorio que a
  chuva e o vento so podem ser vistos no cliente real.
- [ ] **Step 6:** commit.
