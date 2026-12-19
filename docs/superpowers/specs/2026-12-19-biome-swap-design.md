# Mundo (19): modos de troca de biomas

## Intencao

Os 4 modos atuais da aba 19 trocam blocos depois que o jogo gera uma area, mas o bioma continua o original (mobs,
musica, clima). O usuario quer que o mundo pareca outro lugar: dois modos novos que trocam biomas inteiros, de modo que
a area seja gerada pelo proprio jogo como outro bioma.

## Revisao 2: `allbiomes` leve (substitui tudo abaixo que trata de identidade gravada)

O usuario pediu que `allbiomes` nao mexa em musica nem mobs (outras abas ja os randomizam) e que o caminho seja o mais
leve para o jogo rodar. Decisoes (aprovadas):

- **Os blocos gravam o bioma do terreno nos dois modos** (`allbiomes` gera exatamente como `biomes`). Saem: a
  reescrita da identidade no `biomeLayer` (na saida do `generateRegion` e antes dos presets), a regra de sempre dar
  `desert`/`snow`/`swamp`, o circulo de 64 blocos do spawn e a restricao da floresta. Tudo isso fica garantido pelo
  proprio terreno: os 5 existem sempre e o spawn sempre tem terreno da superficie.
- **Seguem o terreno** (porque outras abas ja randomizam, ou para nao travar progresso): mobs e bichos (aba 1), musica
  (aba 16), pesca (aba 18), caixas e vasos (aba 2), itens de invocar chefe, desafios do diario, missoes de pesca, colonos.
- **Usam o bioma sorteado ("identidade")**, so em `allbiomes`:
  - **Clima** (nenhuma outra aba mexe): a chuva desenhada por bloco (`LevelDrawUtils.addRainDrawProcesses`: `canRain`,
    textura e cor da chuva) e o vento por bloco (`WeatherLevelLayer.tickTileEffects`: `getWindModifier`). So no
    cliente; o clima do nivel inteiro (`Level.canRain`, tempo de chuva) fica como o jogo faz.
  - **Salas de bau e ruinas das cavernas**: nas 4 funcoes `place` (classes anonimas de `ChestRoomWorldPreset` e
    `CaveRuinsWorldPreset`) a chamada `Level.getBiome(int, int)` e reescrita (`PresetPlaceBiomePatch`, `MemberSubstitution`)
    para ler a identidade; so a geracao de uma area nova, no servidor. Apenas Deserto, Planicie, Neve e Pantano
    sobrescrevem `getNew{Cave,DeepCave}{ChestRoom,Ruins}Preset`; qualquer outra identidade recebe a sala basica. Com o
    sorteio livre cerca de 76% dos mundos nao teriam identidade `desert`, e sem ela os baus das cavernas profundas do
    deserto (`desertDeepCaveChest`: 50% `dragonsouls`, 10% `sagegritmap`) e as ruinas (20% `dragonsouls`) nao
    existiriam. **Regra (decisao do usuario, por causa das Almas dos Dragoes)**: `desert` esta sempre entre as
    identidades. O sorteio livre e mantido; quando nenhuma origem tirou `desert`, uma origem, escolhida com a chave
    `worldgen-biome-identity-desert` sobre a lista ordenada das origens, passa a ter `desert` (sem repeticao de
    sorteio). Seeds que ja tinham `desert` mantem o mesmo mapa. As salas especiais de planicie, neve e pantano ainda
    podem nao existir. Regioes geradas pela versao anterior mantem o bioma gravado.
- **Sorteio da identidade livre**: um sorteio por bioma de origem, chave `worldgen-biome-identity:<origem>`, entre
  todos os candidatos (os 5 + masmorra, templo, vila pirata e as incursoes) menos `EXCLUDED_IDENTITIES`, que passa a
  ser decidido pelo que a identidade ainda faz (clima e salas de bau/ruinas: excecao ou sala nula). A identidade e uma
  funcao do bioma de terreno (`identityForTerrain`), entao o cliente calcula igual ao servidor so com as settings.
- **Desempenho**: a geracao custa o mesmo que `biomes`. O unico gancho fora da geracao e na saida de
  `Level.getBiome(int, int)`: com `allbiomes` desligado e uma leitura de campo estatico; ligado, so troca o bioma dentro
  de um contexto por thread (desenho da chuva, vento) e por uma tabela por ID numerico; as salas de bau e ruinas nao abrem contexto, so a reescrita da chamada nas 4 funcoes `place`.
- **Mundos antigos**: areas ja geradas com a identidade gravada (versao anterior de `allbiomes`) continuam com ela.

## Decisoes do usuario

- Dois modos novos no mesmo menu de modos da aba 19, junto dos 4 atuais (exclusivos entre si):
  - **Biomas superficiais** (`biomes`): cada um dos 5 biomas da superficie (floresta, planicie, deserto, pantano, neve)
    vira outro, numa troca fixa pela seed. A area e gerada como o bioma novo: terreno, arvores, pedras, agua, mobs,
    musica, clima, e as cavernas e cavernas profundas abaixo.
  - **Todos os biomas** (`allbiomes`): o terreno segue a mesma troca dos 5 (so eles sabem gerar terreno aberto). A
    identidade da area (o bioma gravado em cada bloco: mobs, musica, clima, peixes) pode vir de qualquer bioma,
    inclusive masmorra, templo, vila pirata e os das incursoes. Ex.: floresta com terreno de deserto, mobs e musica do
    cemiterio.
- O spawn do mundo fica sempre num bioma da superficie: no modo `allbiomes`, a identidade da floresta (o bioma onde o
  jogo poe o spawn, `SpawnTileFinder.SPAWN_BIOME`) so sorteia entre os 5 da superficie. Isso nao basta: o
  `SpawnTileFinder` so confere floresta em 8 pontos a 6 regioes de distancia (ou usa a media de uma secao), e em cerca
  de 1 mundo em 20 o bloco do spawn tem outra origem. Por isso, na superficie, todo bloco a ate 64 blocos (distancia
  euclidiana) do `defaultSpawnTile` grava o bioma do terreno (um dos 5, o que o modo `biomes` gravaria) em vez da
  identidade (`BiomeSwap.SPAWN_SURFACE_RADIUS`, na mesma regravacao de antes dos presets). 64 e o alcance que o jogo
  gera em volta do spawn ao criar o mundo e cobre o anel onde nascem os inimigos (700 a 1400 px, ate cerca de 44
  blocos) de quem anda ate 20 blocos do spawn. O spawn e conhecido antes da primeira regiao da superficie ser gerada
  (`WorldEntity.initServer`) e nunca muda depois, entao o mesmo mundo sempre gera igual.
- Abordagem B (escolhida): a troca vale **so na geracao de cada area**. O planejamento do mundo (onde fica o spawn, as
  estruturas ligadas a bioma: entrada da masmorra, vila pirata, templo do deserto, arenas de chefe, vilas) continua
  como o jogo fez com o mapa original. Assim a floresta do spawn ja nasce como outro bioma, e as estruturas aparecem
  no terreno novo (templo do deserto na neve, entrada da masmorra no pantano).
- As caixas "Tambem Dungeon/Templo" e "Tambem Incursoes" continuam valendo so para os 4 modos de blocos; nos modos de
  bioma elas nao fazem nada (a tela as desabilita).
- Como os outros modos, so areas geradas depois de ligar a opcao mudam; num mundo existente aparecem emendas.

## Abordagens consideradas

- **A. Trocar o mapa de biomas em todo lugar** (geracao e planejamento): mundo coerente (templo onde o deserto foi
  parar), mas o spawn continua numa floresta e o comeco parece o jogo normal. Descartada: nao atende "parecer outro
  lugar".
- **B. Trocar so na geracao de cada area** (escolhida): o mundo muda desde o primeiro passo; custo: estruturas fora do
  bioma de costume.
- **C. Trocar so o bioma gravado em cada bloco** (mobs, musica, clima), sem o terreno: descartada, no modo
  superficial a floresta continuaria com cara de floresta.

## Fatos do jogo (1.4.1, decompilado)

- `SurfaceLevel`, `CaveLevel`, `DeepCaveLevel.generateRegion(Region)` leem, para cada bloco,
  `generatorStack.getExpensiveBiome(x, y)` (gravado em `region.biomeLayer`) e `generatorStack.getSpreadBiome(x, y)`
  (escolhe agua, rocha, praia e chao), juntam os biomas encontrados e chamam `biome.generateRegionSurfaceTerrain` /
  `generateRegionCaveTerrain` / `generateRegionDeepCaveTerrain`. Depois, no `finally`, rodam os presets da area
  (`runPresetGenerationInRegion`).
- `GeneratorPlaceFactory` (arvores, pedras etc. de cada bioma) so coloca algo onde `getSpreadBiomeID(x, y)` e o bioma
  dela. Entao trocar `getSpreadBiomeID`/`getExpensiveBiomeID` durante a geracao deixa terreno e decoracao coerentes.
- O planejamento usa `getLazyBiomeID` (spawn em `SpawnTileFinder`, `LevelPresetsRegion`, presets de estrutura e de
  chefe). Na abordagem B ele nao e trocado.
- So floresta, planicie, deserto, pantano e neve implementam a geracao de terreno de superficie, caverna e caverna
  profunda.
- Mobs que nascem: `Level.getMobSpawnTable` usa `getBiome(x, y).getMobSpawnTable(level)`, ou seja, o bioma gravado no
  bloco. Musica, clima e pesca tambem leem esse bioma.
- Biomas registrados: `forest`, `plains`, `desert`, `swamp`, `snow` (superficie); `dungeon`, `piratevillage`,
  `temple`; incursoes `forestdeepcave`, `snowdeepcave`, `swampdeepcave`, `desertdeepcave`, `slimecave`, `graveyard`,
  `spidercastle`, `crystalhollow`, `scrapyard`, `settlementruins`, `ascendedvoid`; especiais `unknown`, `trialroom`,
  `deathsdomain`, `sunarena`, `moonarena`.

## Regras

- **Troca do terreno** (os dois modos): desarranjo dos 5 biomas de superficie (permutacao sem ponto fixo: nenhum bioma
  fica como ele mesmo), sorteado pela seed com a chave `worldgen-biomes` sobre os IDs ordenados. Vale para superficie,
  cavernas e cavernas profundas (o mesmo mapa). (Decisao do Claude: "cada um vira outro"; uma permutacao comum poderia
  deixar o mundo igual ao normal.)
- **Identidade** (bioma gravado no bloco):
  - `biomes`: igual a troca do terreno.
  - `allbiomes`: um sorteio por bioma de origem, chave `worldgen-biome-identity:<bioma de origem>`, entre o conjunto
    "todos" (os 5 + `dungeon`, `piratevillage`, `temple` + as 11 de incursao). `forest` sorteia so entre os 5. Fora do
    conjunto: `unknown`, `trialroom`, `deathsdomain`, `sunarena`, `moonarena`. O sorteio e livre: um bioma pode
    continuar com a propria identidade.
  - `allbiomes` sempre da as identidades `desert`, `snow` e `swamp` (cada uma a pelo menos uma origem): o mapa inteiro
    e sorteado de novo, com a chave `worldgen-biome-identity:<bioma de origem>#<n>` na tentativa n > 0, ate que as
    tres aparecam (cerca de 1 tentativa em 45 passa). Motivo: os itens que invocam chefes conferem o bioma gravado no
    bloco (`canPlace`): Ancient Vulture precisa de `DesertBiome`, Swamp Guardian de `SwampBiome`, Queen Spider de
    caverna + `SnowBiome`, Cryo Queen de caverna profunda + `SnowBiome`, Pest Warden de caverna profunda +
    `SwampBiome`. Com o sorteio livre, cerca de 97% dos mundos perdiam pelo menos uma das tres, e esses chefes nunca
    poderiam ser invocados (trava de progresso). (Decisao do controlador na revisao final.)
  - A identidade depende so do bioma de origem: a mesma na superficie, na caverna e na caverna profunda abaixo.
    (Decisao do Claude.)
  - Biomas que nao funcionam como identidade saem do conjunto por uma lista fixa no codigo, decidida pelo construtor
    testando cada candidato: sai quem lanca excecao ao pedir a tabela de mobs, a musica ou a pesca num nivel de
    superficie ou de caverna, ou cuja tabela de mobs fica vazia nos dois (a area ficaria sem inimigos). A lista vai no
    spoiler. (Decisao do Claude.)
- **Clientes e multiplayer**: clientes nunca geram areas; a identidade fica gravada no `biomeLayer`, que o jogo salva e
  manda aos clientes. Nada extra alem das settings iguais, que o mod ja sincroniza.
- **Emendas**: entre uma area velha e uma nova (terreno ou identidade diferentes), a emenda e aceita, sem tratamento.
- **So na geracao**: a troca so vale enquanto o jogo gera uma area de `SurfaceLevel`, `CaveLevel` ou `DeepCaveLevel`
  (classe exata), num nivel que nao e de cliente: o do servidor e tambem o `SurfaceLevel` do fundo do menu principal
  (que nao tem cliente nem servidor). Fora disso (planejamento, `getLazyBiomeID`, outros niveis, clientes) nada muda.
- **Identidade antes dos presets**: em `allbiomes`, a area recebe as identidades na entrada de
  `WorldEntity.runPresetGenerationInRegion` (chamado no `finally` do `generateRegion`, depois do laco principal), antes
  de qualquer preset rodar. As salas de bau e ruinas das cavernas escolhem a sala por `level.getBiome` no centro;
  reescrevendo so na saida, a area atual ainda tinha o terreno e as vizinhas geradas antes ja tinham a identidade, e a
  sala dependia da ordem de exploracao. As areas que um preset gera (grupo de geracao, `ensureRegionsAreGenerated`)
  passam pelo proprio `generateRegion`, e portanto por essa entrada, antes de o preset le-las.
- **Limites de `allbiomes`**: o que depende do bioma gravado pode ficar indisponivel quando nenhuma area tem aquela
  identidade: desafios do diario (matar zumbis na superficie da floresta), missoes de pesca do pescador, colonos que
  so aparecem num bioma, a fonte do oasis dos cavelings. Os chefes de deserto, neve e pantano ficam garantidos pela
  regra acima.
- Determinismo: tudo vem da seed e de IDs de string, nunca de IDs numericos (o mapeamento por ID numerico so guarda o
  resultado). Mesma seed, mesma troca, em qualquer maquina.
- Desligado (`worldGen` false) ou num modo de blocos: o jogo gera como sempre.

## Settings, tela, spoiler

- `worldGenMode` ganha `biomes` e `allbiomes`; o comentario do cfg (portugues sem acento) e o dropdown da aba 19
  (`Lang.t`: "Troca de Biomas Superficiais" / "Surface Biome Swap", "Troca de Todos os Biomas" / "All Biome Swap")
  ganham os dois. `worldGenDensity` e as caixas de Dungeon/Incursoes ficam desabilitadas nesses modos.
- `/srs` e README mostram os modos novos.
- Spoiler, secao 19: nos modos de bioma, as linhas `bioma original -> terreno` e, em `allbiomes`,
  `bioma original -> identidade`, ordenadas por ID.

## Testes (`srs test`)

- Pura: a troca dos 5 e uma bijecao sem ponto fixo (varias seeds); a identidade em `allbiomes` vem do conjunto e sempre inclui `desert`, `snow` e `swamp`; `forest` sempre vira um dos 5;
  mesma seed, mesmo resultado.
- Geracao: com um modo de bioma, gerar areas novas e conferir que o bioma gravado em cada bloco e o mapeado do original
  (`getExpensiveBiomeID` sem a troca) e que o chao bate com o bioma do terreno (ex.: area de floresta que virou deserto
  tem areia); cavernas e uma caverna profunda abaixo tambem; o bioma gravado ja e a identidade quando os presets da
  area comecam (`wgb-presets`).
- Fora da geracao: `getLazyBiomeID` e o spawn do mundo continuam os do jogo.
- Spawn (`wgb-spawn`): o bloco do spawn e todo bloco a ate 64 blocos dele gravam um bioma da superficie, qualquer que
  seja a origem.
- Desligado/modo de blocos: nada trocado.
- Mobs: um mob sorteado da tabela de uma area trocada vem da tabela do bioma de identidade; em `allbiomes`, um sorteio
  em cada bioma de identidade possivel, na superficie e na caverna, nao lanca excecao.
- Precisa de mundo novo criado com o modo ja no cfg (como os `wg-*`).

## Nao objetivos

- Trocar o planejamento (spawn, estruturas, arenas): fica como o jogo fez.
- Gerar terreno proprio para masmorra, templo, vila pirata ou incursoes no mundo aberto.
- Mudar os niveis de masmorra, templo e incursoes.
- Combinar troca de biomas com a troca de blocos ao mesmo tempo.

## Anti-objetivos

- Crash ou area que falha ao gerar (o jogo enche de agua uma area cuja geracao lancou excecao).
- Comeco impossivel: o spawn, e tudo a ate 64 blocos dele, tem de ser num terreno e identidade de superficie
  (`wgb-spawn` confere cada bloco do raio).
- Entrada, escada ou estrutura de progressao que some ou fica inacessivel.
- Mundo diferente com a mesma seed.

## Para o construtor

O hook exato (sugestao: um marcador por thread ligado na entrada/saida dos tres `generateRegion` e a troca na saida
de `getExpensiveBiomeID`/`getSpreadBiomeID` quando marcado, mais a reescrita do `biomeLayer` com a identidade na saida
do `generateRegion`), se a reescrita da identidade usa o bioma original ou o de terreno como chave, os biomas que saem
do conjunto "todos" por nao funcionarem, e como os presets que rodam dentro do `finally` (e consultam
`getSpreadBiomeID`) se comportam com a troca ligada.
