# Mundo (19), etapa 2: Dungeon e Templo

Continuacao de `2026-12-18-world-generation-design.md` (etapa 1). Tudo que nao esta aqui segue a etapa 1.

## Intencao

O jogador que liga a opcao 19 quer o mundo inteiro sorteado, inclusive a Dungeon e o Templo, que ficaram de fora
porque nao sao gerados por regiao. Mas tambem quer poder deixar esses dois normais enquanto o resto vira caos: por
isso a etapa 2 tem caixa propria.

## Decisoes do usuario

- Caixa nova na aba 19: "Também Dungeon e Templo" / "Also Dungeon and Temple", desligada por padrao, usando o mesmo
  modo (`worldGenMode`) e a mesma densidade (`worldGenDensity`) do mundo. So vale com `worldGen` ligado.
- Arenas dos chefes (`DungeonArenaLevel`, `TempleArenaLevel`) ficam como o jogo gera: sao protegidas (nada se quebra
  nem se coloca la dentro) e o chefe espera no centro.
- O resto da proposta foi aprovado como escrito (abaixo).

## Objetivos

- Setting `worldGenDungeons` (boolean, padrao `false`): cfg com comentario em portugues sem acento, `/srs`, README,
  spoiler (linha na secao "19 - Mundo"), checkbox na aba 19 habilitada so com `worldGen` ligado.
- Niveis: `DungeonLevel` (exceto a subclasse `DungeonArenaLevel`) e o `TempleLevel` criado por `TempleLevel.generateNew`
  (o `TempleArenaLevel` nao passa por ele). So quando o nivel e gerado agora, na primeira entrada; nada roda ao carregar
  um nivel salvo.
- Mesmas decisoes por bloco da etapa 1 (`decideTile`/`decideObject`, `levelKey(level)` pelo identificador do nivel,
  que ja e unico por dungeon/templo), mesmos modos e densidade, mesma regra de objetos invalidos -> ar, baus sorteados
  com 50% de loot, `tickValid`/margens antes da checagem.
- O nivel inteiro e processado de uma vez, depois da geracao: os aneis seguros e os preservados sao calculados para o
  nivel todo antes de escrever, entao um anel nunca e cortado na borda de uma regiao.
- Preservados: como na etapa 1 (protegidos por classe em todos os modos; fora do Caos Total tambem multi-bloco, baus
  com itens e objetos sem categoria) mais o santuario do Templo (`TempleShrinePreset`, 5x6: identificado pela pintura
  epica que ele recebe) em todos os modos: tile e todas as camadas como gerados.
- Aneis seguros (todos os modos): cada saida/entrada (`dungeonexit`, `dungeonentrance`, `templeexit`,
  `templeentrance`, ja nas `ENTRANCE_CLASSES`) e cada mob colocado pela geracao. Nao ha spawn do mundo aqui.
- Caos Total: o labirinto, os corredores e os baus somem como o resto (nao ha garantia de caminho, so os aneis).
- Modos que mantem o desenho (respectful, category, walls): ar continua ar, entao o caminho da chegada ate a entrada da
  arena continua livre de objetos. Limite de nivel de picareta das paredes sorteadas segue o original (dungeonwall 1,
  deepsandstonewall 9), como na etapa 1.

## Nao-objetivos

- Arenas, incursoes, trials, dominios de chefe, niveis de outros mods.
- Mudar Dungeons/Templos ja gerados.
- Garantir caminho no Caos Total.

## Anti-objetivos

- Ficar preso na chegada da Dungeon/Templo ou sem conseguir chegar a entrada da arena nos modos que mantem o desenho.
- Crash, erro no log ou objeto quebrado ao entrar pela primeira vez.
- Mudar a geracao com `worldGenDungeons` desligado (nada roda).

## Abordagens

1. **Processar o nivel inteiro na saida da geracao (escolhida):** exit de `DungeonLevel.generateLevel()` e de
   `TempleLevel.generateNew(...)`; uma passada que coleta centros de anel e preservados no nivel todo e depois aplica
   regiao por regiao com a mesma logica da etapa 1. Reaproveita tudo e nao corta aneis.
2. Processar cada regiao isolada (como a etapa 1): cortaria aneis nas bordas sem necessidade, ja que o nivel inteiro
   existe nesse momento.
3. Patch dentro dos presets/ModularGeneration: fragil e espalhado por dezenas de classes.

## Escolhas minhas (podem ser revistas)

- O santuario do Templo e preservado em todos os modos, inclusive o Caos Total (e um quebra-cabeca pequeno com
  moedas e uma pintura rara).
- O caminho "livre" nos modos que mantem o desenho conta so objetos; chao liquido sorteado (agua/lava) no corredor e
  aceito como na etapa 1.
- Testes: o `srs test` gera uma Dungeon e um Templo novos em memoria (identificadores proprios do teste) e confere as
  regras; tambem gera uma arena de cada e confere que nada foi processado.
