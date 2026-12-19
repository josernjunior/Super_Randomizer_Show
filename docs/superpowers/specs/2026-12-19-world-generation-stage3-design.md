# Mundo (19), etapa 3: Incursoes

Continuacao de `2026-12-18-world-generation-design.md` (etapa 1) e `2026-12-18-world-generation-stage2-design.md`
(etapa 2). Tudo que nao esta aqui segue essas duas.

## Intencao

O jogador que liga a opcao 19 quer tambem o fim de jogo sorteado. As incursoes sao geradas de novo a cada portal
aberto no altar, entao o sorteio vale ate num mundo antigo, sem mexer em nada salvo. Como na etapa 2, a etapa 3 tem
caixa propria para quem quer o mundo em caos e as incursoes normais (ou o contrario).

## Decisoes do usuario

- Etapa 3 = so as incursoes (nao a sala do desafio runico, nao as arenas de chefe, nao regioes ja salvas).
- Caixa nova na aba 19: "Também Incursões" / "Also Incursions", desligada por padrao, mesmo modo (`worldGenMode`) e
  mesma densidade (`worldGenDensity`) do mundo. So vale com `worldGen` ligado.
- O desenho abaixo foi aprovado como escrito.

## Fatos do jogo (1.4.1, decompilado)

- Toda incursao nasce em `BiomeMissionIncursionData.getNewIncursionLevel(FallenAltarObjectEntity, LevelIdentifier,
  Server, WorldEntity, AltarData)`, que chama `IncursionBiome.getNewIncursionLevel(...)` (o construtor do nivel gera
  tudo). As 4 missoes (`BiomeExtractionIncursionData`, `BiomeHuntIncursionData`, `BiomeTrialIncursionData`,
  `BiomeAscendedIncursionData`) sobrescrevem o metodo, chamam `super` e depois `makeServerLevel` e adicionam o evento
  da missao. Quem chama e o gerador de `FallenAltarObjectEntity.enterIncursion`, so na primeira entrada; o nivel fica
  salvo ate a incursao terminar (`completeOpenIncursion` o apaga). Identificador: `"incursion" + uniqueID`.
- Niveis: `SlimeCave`, `Graveyard`, `SpiderCastle`, `ForestDeepCave`, `Scrapyard`, `SnowDeepCave`, `SwampDeepCave`,
  `CrystalHollow`, `DesertDeepCave` (`*IncursionLevel`), `SettlementRuinsIncursionLevel` (copia em ruinas da area do
  assentamento em volta do altar) e as arenas `MoonArenaIncursionLevel`/`SunArenaIncursionLevel`.
- O portal de volta e um mob (`returnportal`, `IncursionLevel.getReturnPortalPosition()`), no centro do circulo de
  chegada de `IncursionBiome.generateEntrance` (diametro 30, ou 20 num bioma; 1,5x com a vantagem `BIGGER_ARENA`).
  O portal do chefe e o chefe aparecem nesse circulo (`getBossSpawnPosition()`), menos no Ferro-Velho (Scrapyard):
  `ScrapyardIncursionLevel` poe o chefe dentro do `ScrapyardArenaPreset` (53x78, no topo do nivel, longe do portal),
  cujos blocos sao protegidos (`setProtectedArea` -> `regionManager.setTileProtected`; o jogador nao quebra nada la).
  As Ruinas de Assentamento tambem protegem a borda de 5 blocos.
- Missao de extracao: `ExtractionIncursionEvent.init` (logo depois da geracao) conta os objetos com
  `isIncursionExtractionObject` (minerios como `tungstenoredeeprock`, `FuelSkullEncasingObject`, `PearlescentShardObject`)
  e a missao termina quando 80% deles foram quebrados. Esses mesmos minerios existem nas cavernas profundas (etapa 1).
  Os 9 biomas de caverna e castelo geram objetos de extracao.
- As Ruinas de Assentamento so usam a missao de ascensao (`BiomeAscendedIncursionData`): `AscendedIncursionEvent.init`
  conta os pilares (`ascendedpylon`, `AscendedPylonObject`, 3 por nivel via `AscendedPylonAreaPreset`) e a missao
  termina quando todos foram quebrados; sem pilares ela termina na hora.
- Os minerios de recurso (`upgradeShardsRockID`, `alchemyShardsRockID`, `essenceRockID`, tungstenio, minerios da
  cripta) tem `GameObject.isOre` (`RockOreObject`, `SingleOreRockSmall`). As vantagens geram presets e veios
  (`generatePresetsBasedOnPerks`, `generateOresBasedOnPerks`: `EssenceVeinCanSpawnPerk`, `MegaUpgradeShardVeinPerk`)
  dentro do construtor do nivel, antes do hook; so `onIncursionLevelGenerated` roda depois.
- Recompensas caem no chao ao completar (`markCanComplete`); nao ha bau de recompensa.

## Objetivos

- Setting `worldGenIncursions` (boolean, padrao `false`): cfg com comentario sem acento, `/srs`, README, spoiler,
  checkbox na aba 19 habilitada so com `worldGen` ligado.
- Hook: saida de `BiomeMissionIncursionData.getNewIncursionLevel` (corpo da classe base; as 4 missoes passam por ele
  via `super`, antes de `makeServerLevel` e do evento, entao a contagem da extracao ja ve o nivel sorteado). So
  servidor; so niveis novos.
- Niveis processados: os 10 acima por classe exata; as arenas da Lua e do Sol ficam como o jogo gera.
- Mesmas decisoes por bloco, modos, densidade, objetos invalidos -> ar, baus sorteados com 50% de loot e a passada
  final no nivel inteiro da etapa 2 (margens recalculadas, objetos invalidos -> ar com vizinhos rechecados).
- Preservados (tile e todas as camadas como gerados):
  - em todos os modos: os da etapa 1 (protegidos por classe) e, so nas incursoes (na etapa 1/2 nada muda), todo bloco
    com, em qualquer camada, um objeto que a missao conta (`isIncursionExtractionObject`, pilar `AscendedPylonObject`)
    ou um minerio (`GameObject.isOre`: fragmentos, essencias, tungstenio, cripta, veios das vantagens), e todo bloco
    protegido (`isTileProtectedByRegion`: a arena do Ferro-Velho, a borda das Ruinas);
  - fora do Caos Total: os da etapa 1 (multi-bloco, baus com itens, sem categoria) e os circulos da arena em volta do
    portal de volta e de `getBossSpawnPosition()` (raio 16 blocos, 23 com `BIGGER_ARENA`; os dois sao o mesmo ponto
    fora do Ferro-Velho).
- Aneis seguros (todos os modos): o portal de volta e cada mob que a geracao colocou, mais objetos `isEntrance`,
  calculados no nivel inteiro.
- Sem conserto de caminho: as incursoes sao cavernas abertas e, fora do Caos Total, ar continua ar.

## Nao-objetivos

- Arenas da Lua e do Sol, sala do desafio runico, dominios de chefe, niveis de outros mods (classe exata).
- Incursoes ja abertas (nivel ja gerado) e coisas que vantagens ou modificadores colocam depois da geracao
  (`onIncursionLevelGenerated` roda depois do hook): ficam como o jogo as poe.
- Garantir caminho no Caos Total.

## Anti-objetivos

- Missao de extracao ou de ascensao impossivel (objetos da missao trocados ou contagem zerada).
- Chegar dentro de parede, lava ou objeto; arena do chefe cheia de objetos ou liquido fora do Caos Total.
- Crash, erro no log ou objeto quebrado ao entrar.
- Mudar qualquer coisa com `worldGenIncursions` desligado, ou mudar a etapa 1/2.

## Abordagens

1. **Hook na saida de `BiomeMissionIncursionData.getNewIncursionLevel` (escolhida):** um patch so cobre as 10
   incursoes e as 4 missoes, roda antes do evento da missao contar a extracao e reaproveita o corpo do nivel inteiro da
   etapa 2.
2. Um patch por construtor de nivel (12 classes): mais patches, e o tipo de missao (`AltarData`, vantagem de arena) nao
   chega ao construtor do mesmo jeito.
3. No gerador de `FallenAltarObjectEntity.enterIncursion`: e uma lambda, dificil de alcancar, e roda depois do evento
   da missao.

## Escolhas minhas (podem ser revistas)

- Minerios de extracao e pilares preservados tambem no Caos Total (sem eles a missao trava ou acaba na hora), e os
  minerios de recurso tambem (sao a recompensa de explorar a incursao).
- O circulo da arena e preservado inteiro fora do Caos Total (raio 16/23 cobre o diametro 30/45 do jogo); no Caos Total
  sobra so o anel do portal (e os blocos protegidos, como a arena do Ferro-Velho).
- Testes no `srs test`: cada incursao gerada em memoria pelo caminho do hook, com identificador proprio do teste,
  conferida bloco a bloco; a Ruinas de Assentamento, que precisa de um altar, so se der para testar sem mexer no mundo
  (senao pulada com linha no log).
