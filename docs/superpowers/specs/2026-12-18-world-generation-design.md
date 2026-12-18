# Aba 19 - Geracao do mundo (design)

Data: 2026-12-18. Mod: Super Randomizer Show (Necesse 1.4.1).

## Intencao

O jogador quer um mundo gerado "com numeros diferentes" dos do jogo: cada posicao sorteada da forma mais aleatoria
possivel (chao, agua, lava, parede, armadilha, placa...). E um modo de diversao/caos, no espirito do resto do mod: tudo
deterministico pela seed. Quatro intensidades, da mais destrutiva a mais leve.

## Modos (setting `worldGenMode`)

| Valor | Nome na aba | O que faz |
|---|---|---|
| `total` | Caos Total | Ignora tudo o que o jogo gerou: cavernas, entradas, escadas, baus, vilas, estruturas. Cada posicao sorteia um chao qualquer (inclui agua, lava e outros liquidos) e depois sorteia se tem objeto (chance = `worldGenDensity`); se tiver, um objeto qualquer de 1 bloco (paredes, rochas, minerios, plantas, arvores, moveis, luzes, estacoes, decoracao, armadilhas, placas). |
| `respectful` | Caos Respeitoso | Respeita o desenho original: onde havia chao vazio fica chao vazio (sorteado entre todos os chaos, liquidos inclusive) e onde havia objeto fica objeto (sorteado entre todos os objetos de 1 bloco). Preserva os objetos importantes (lista abaixo). |
| `category` | Caos Categoria | Como o Respeitoso, mas cada bloco sorteia dentro da propria categoria: liquido -> liquido, terreno natural -> terreno natural, piso -> piso, parede -> parede, rocha/minerio -> rocha/minerio, planta -> planta, arvore -> arvore, armadilha -> armadilha, etc. Preserva os objetos importantes. |
| `walls` | So Paredes | So troca paredes e rochas: cada uma vira uma parede ou rocha qualquer, bloco a bloco. Chao, liquidos e os outros objetos ficam como o jogo gerou. Preserva os objetos importantes. |

O sorteio e por bloco (nao uma tabela fixa "todo X vira Y"): cada posicao e independente.

## Objetivos

- Uma caixa "Randomizar a geracao do mundo" (`worldGen`, padrao desligado), o seletor de modo e, so no Caos Total, um
  slider de densidade de objetos (`worldGenDensity`, 0.0 a 0.9, padrao 0.3).
- Mesmo seed + mesmo andar + mesma posicao = mesmo resultado, em qualquer maquina e lista de mods.
- Funciona em multiplayer sem nada extra (a geracao e so no servidor).

## Nao-objetivos

- Mudar regioes ja geradas/salvas. So regioes geradas depois de ligar a opcao mudam (como os animais do item 1).
- Mudar incursoes, salas de trial, dominios de chefe (Deaths Domain, Ascended Void) ou niveis de outros mods: so os
  niveis do mundo aberto (`BiomeGeneratorStackLevel`: superficie, caverna, caverna profunda).
- **Etapa 2 (decidido pelo usuario, fora desta entrega):** Dungeon e Templo (`DungeonLevel`, `TempleLevel` e arenas).
  Sao gerados inteiros, nao por regiao, e cheios de pecas obrigatorias (arena do Void Wizard, entrada do templo):
  precisam de outro hook e de lista propria de preservados.
- Garantir que o Caos Total seja "zeravel": o usuario quer explicitamente que ele destrua entradas, baus e vilas.

## Anti-objetivos (falhou mesmo que "funcione")

- Crash, objeto quebrado (multi-bloco pela metade, ObjectEntity orfa ou faltando) ou erro no log ao gerar regioes.
- Seeds deixando de reproduzir (usar IDs numericos ou ordem de iteracao do registro).
- Nos modos que preservam: o jogador preso porque uma escada/entrada/altar sumiu, ou parede impossivel de minerar no
  caminho de progresso.

## Restricoes do projeto

- Java 8 no `src/`. Toda aleatoriedade via `SeedRandom` (chave com seed + string). Por bloco, sortear com um hash de
  `SeedRandom.mix(seed, "worldgen:" + levelIdentifier)` misturado com tileX, tileY e um sal por tipo de sorteio; os pools
  sao listas ordenadas por stringID.
- Uma classe de patch por hook em `srs/patches/`, delegando a `srs/random/WorldGenRandomizer`.
- Textos do jogador em portugues sem acento; na aba, `Lang.t(pt, en)`.

## Abordagens consideradas

1. **Pos-processar cada regiao logo depois de o jogo gera-la (escolhida).** O gerador original roda inteiro; em
   seguida o mod reescreve a regiao. Um hook so, cobre superficie/cavernas, e o mod sabe o que o jogo colocou (baus,
   escadas, entradas) para preservar nos modos respeitosos ou apagar no Caos Total.
2. Gerador proprio no lugar do original: perde estruturas e escadas nos modos respeitosos; descartada.
3. Interceptar cada `setTile`/`setObject` durante a geracao: a geracao le de volta o que acabou de colocar (cavernas,
   presets checando espaco), entao trocar no meio quebra as estruturas; descartada.

## Como funciona (decidido)

- **Hook:** depois de `Level.generateRegion(Region)` concluir para uma regiao nova, so no servidor, so em
  `BiomeGeneratorStackLevel`. O ponto exato (exit de `onRegionGenerated` da base, chamado pelos `super` das subclasses,
  ou o fluxo de `RegionManager.loadNewRegion`) fica com o construtor, que deve confirmar no codigo 1.4.1 e garantir
  que a reescrita entra antes de a regiao ir para os clientes e de a luz ser calculada (ou recalcular a luz).
- **Pools** (montados uma vez em `postInit`, por stringID ordenado):
  - Chaos: todos os `GameTile` exceto tecnicos/vazios (tile vazio, tiles so de trial/incursao/dominio que quebram fora
    deles). Categorias para o modo `category`: liquido (`isLiquid`), terreno natural, piso (mesma ideia de
    `VisualGroups.tileGroup`).
  - Objetos: so objetos de 1 bloco (`!isMultiTile()`), colocaveis num nivel normal, sem o objeto "ar". Categorias:
    reaproveitar a classificacao por nome de `VisualGroups.objectGroup` (trees, walls, rocks, plants, traps, stations,
    lights, furniture, decor) mais placas como categoria propria.
- **Preservados** (modos `respectful`, `category`, `walls`): escadas e entradas/saidas (ladder, dungeon, temple,
  trial), altares e pedestais de chefe, os baus com itens que o jogo gerou (o conteudo fica), bandeira de
  assentamento, e todo objeto multi-bloco (trocar so um pedaco o quebraria). Chao sob objeto preservado nao vira
  liquido.
- **Pontos seguros (todos os modos, decidido):** o spawn do mundo, o ponto de chegada de cada escada/entrada e o lugar
  de cada mob que a geracao colocou (aldeoes, piratas, guardas, chefes esperando na arena), cada um com os 8 blocos em
  volta, viram chao comum (nao liquido) sem objeto. Os mobs ficam. A escada de chegada que o jogo gera ao descer/subir
  tambem fica. No Caos Total isso vale mesmo apagando todo o resto; nos modos que preservam, esses lugares contam como
  preservados. Objetivo: o jogador nunca cai num loop de mortes nem fica preso num andar.
- **Baus no sorteio (decidido):** baus/armazenamentos de 1 bloco entram no pool de objetos (Caos Total e Respeitoso; na
  categoria propria no Categoria). Um bau sorteado vem vazio ou, com uma chance sorteada por posicao, com itens de uma
  das tabelas de loot de bau do proprio jogo, escolhida pela seed e pela posicao. Nos modos que preservam, os baus com
  itens que o jogo gerou continuam onde estao. Escadas, entradas, altares e pedestais de chefe nunca saem do sorteio.
  Placas e armadilhas entram.
- **Limite de tier** (modos que preservam): rocha/minerio so vira rocha/minerio de tier de picareta menor ou igual ao do
  original, para nao bloquear o progresso. No Caos Total nao ha limite.
- **Caos Total:** limpa todas as camadas de objeto da regiao (remove ObjectEntities junto), depois chao e objeto
  sorteados por bloco. Rotacao do objeto tambem sorteada quando o objeto gira.
- **ObjectEntities:** usar o mesmo caminho que a geracao usa ao colocar objetos, para baus, placas e armadilhas
  ganharem a entidade certa e objetos trocados perderem a antiga.
- **Spoiler:** secao "19 - Mundo" com modo, densidade e o tamanho de cada pool/categoria (nao da para listar bloco a
  bloco).
- **Aba 19 "Mundo" / "World":** caixa, dropdown de modo (os 4 nomes acima, PT e EN), slider de densidade visivel so com
  o Caos Total, e o aviso "So vale para areas ainda nao exploradas do mundo."
- **cfg:** `worldGen`, `worldGenMode`, `worldGenDensity`, com comentario em portugues, como os outros.
- **srs test:** processar regioes num nivel de teste em cada modo ligado: sem excecao, o mesmo resultado duas vezes,
  nenhum multi-bloco quebrado, preservados intactos (modos que preservam), nenhum objeto fora do pool.

## Escolhas minhas (para o usuario conferir)

- Densidade padrao de 30% no Caos Total (acima de ~50% o mapa vira uma parede so).
- O chao dos pontos seguros e o chao natural do bioma que o jogo gerou ali (grama, pedra de caverna...).
- Bau sorteado: 50% de chance de vir com itens; a tabela vem de todas as tabelas de bau do jogo (cavernas, ruinas,
  vilas...), nao so a do bioma local, para ser caos de verdade.
- O Caos Total apaga os baus que o jogo gerou, inclusive os de Dragon Souls do deserto profundo; a opcao do item 1
  (`dragonSoulsDrops`) continua sendo a rede de seguranca para esse item.
- Incursoes e niveis especiais ficam fora.

## Fica para o construtor

- Ponto exato do hook e a ordem em relacao a `onLayerLoaded`/luz/envio aos clientes.
- Presets que atravessam regioes (`startPresetGenerationInRegion` + dirty region tracking) escrevem em regioes vizinhas
  ja processadas: decidir se reprocessa os blocos sujos (Caos Total) ou aceita a sobra como limitacao documentada.
- Lista exata de tiles/objetos tecnicos fora dos pools, testada no `srs test`.
