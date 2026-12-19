# Aparecimento de mobs (1), 1.3: IAs extras

## Intencao

Quem joga o randomizer quer que os inimigos tambem se comportem de um jeito inesperado, nao so aparecam em outro
lugar. A opcao 1.3 da a cada tipo de mob um comportamento a mais, sorteado pela seed entre 25 IAs novas com nomes
divertidos. O jogador escolhe quais das 25 podem sair e quem as recebe (inimigos, inimigos sem chefes, ou inimigos e
NPCs). Desligada por padrao.

## Decisoes do usuario

- Opcao nova na aba 1 (Aparecimento de mobs), depois da lista 1.2: "1.3 - IAs extras", desligada por padrao.
- Cada IA tem uma caixa propria para ligar/desligar (todas marcadas por padrao).
- Modos: para todos os inimigos (com chefes), para todos exceto chefes, para todos incluindo NPCs.
- 25 IAs, nomes e comportamentos na tabela abaixo (20 aprovadas na primeira rodada; o usuario pediu mais 5: Orbita
  Padrao, Orbita Espiral, Sugador de Cerebros "que gruda no jogador", e duas a criterio do Claude).
- Sorteio por tipo de mob e pela seed (todo zumbi do mundo tem a mesma IA extra), uma IA por mob, listado no spoiler.
- A IA extra e uma camada a mais: a IA original do mob continua rodando.

## Fatos do jogo (1.4.1, decompilado)

- Cada mob tem `public BehaviourTreeAI<?> ai` (`Mob`), uma arvore de `AINode`s criada no `init()` do mob. So o
  servidor roda a IA: `Mob.serverTick` chama `ai.tick()` (se o mob nao esta montado); os clientes recebem posicao por
  pacote de movimento.
- O jogo depende do tipo exato da arvore: `HumanMob` faz `(HumanAI) this.ai.tree`, `BirdCritterRunAINode` e as
  cabecas dos Flying Spirits fazem cast da arvore de outro mob. Trocar ou embrulhar a arvore quebra isso.
- A IA dos NPCs (`HumanAI`, um `SelectorAINode`) cuida de missao, interacao, comandos do jogador, esconder em casa com
  pouca vida, encarar, buscar alvo (`HumanTargetFinderAI`: ataca hostis e raiders), trabalhos do assentamento, voltar
  para casa na raid, dormir, conversar e vagar. NPCs so atacam jogadores se forem irritados (`HumanAngerTargetAINode`).
- O alvo de combate fica no blackboard: `blackboard.getObject(Mob.class, "currentTarget")` (73 usos; `"chaserTarget"`
  e `"focusTarget"` em poucos casos).
- Todo acerto no servidor passa por `Mob.isServerHit` (o mod ja tem `MobIsServerHitPatch`).
- Pecas de chefe: `WormMobBody` e as listadas em `MobChoices.BOSS_PARTS`.

## Arquitetura (aprovada)

Camada por cima da IA original, nunca no lugar dela:

- Hook na saida de `BehaviourTreeAI.tick()` (ou de `Mob.serverTick`, a escolha do construtor), so servidor: chama o
  tick da IA extra do mob, se ele tiver uma. O que precisa reagir a acertos (dar ou levar dano) entra pelo
  `MobIsServerHitPatch`, que ja existe.
- A IA extra age so enquanto o mob tem alvo de combate (`currentTarget`, com os outros dois como reserva), exceto
  quando a descricao diz outra coisa (Sete Vidas, Pavio Curto, Teimoso, Porco-Espinho reagem a acertos/morte). Um NPC
  trabalhando, dormindo ou conversando fica igual ao original; ele so muda quando luta.
- O alvo e sempre o que a IA original escolheu. Assim um NPC nunca usa a IA extra contra o jogador (a nao ser que ele
  mesmo ja esteja atacando o jogador), e um inimigo usa contra quem ele ja persegue.
- Dano, projeteis e eventos criados pela IA extra tem o mob como dono, para que as regras do jogo de quem pode acertar
  quem valham (projetil de NPC nao acerta jogador). O construtor confirma isso no codigo de `Projectile.canHit` e dos
  eventos usados.
- Movimento extra (teleporte, investida, orbitas, zigue-zague, grudar) sobrepoe o movimento da IA original so enquanto
  esta ativo; ataques da IA original continuam. Nunca teleporta/move para dentro de parede ou liquido (checa colisao;
  se nao der, nao faz). A posicao chega aos clientes pelo pacote de movimento normal.
- Estado por mob so em memoria (nada salvo). Recarregar o mundo zera cooldowns e o "Sete Vidas" ja usado.
- Uma IA extra que lanca excecao e desligada para aquele mob e logada uma vez (como `SafeTick`); o mob segue com a IA
  original.
- Efeitos visiveis usam o que o jogo ja sincroniza: buffs (`buffManager.addBuff(..., true)`), projeteis, level events,
  pacotes de movimento. Nada de texturas ou pacotes novos. Quando nao houver buff vanilla com o efeito (velocidade
  exata, invulnerabilidade curta, invisibilidade, regeneracao), o mod pode registrar buffs proprios escondidos (sem
  icone, sem textura, registrados no `init` dos dois lados, como o `ArenaBossGuard` ja registrado), para os clientes
  verem o mesmo que o servidor. (Decisao do Claude.)

## Quem recebe

Mob elegivel (decidido pela classe/flags do mob presente, ou seja, depois da troca de aparecimento):

- Nunca: segmentos de corpo e pescocos (`WormMobBody`, `mutanthydraneck`, `mutanthydrahead` e as outras pecas de
  `MobChoices.BOSS_PARTS` que nao sao lutadores), mobs seguindo um jogador (invocacoes, pets), montarias, jogadores,
  mobs que nao sao combatentes (portal de retorno, bonecos de treino e afins: o construtor define o criterio e lista
  as exclusoes no spoiler). (Decisao do Claude.)
- Os lutadores de iniciadores de chefe (`MobPools.fighters`: `sage`, `grit`, `corruptedsage`, `corruptedgrit`) contam
  como chefes: recebem IA em `enemies`/`withnpcs`, ficam fora em `noboss`. O iniciador (placeholder) nao recebe.
  (Decisao do Claude.)
- Modo `enemies` (padrao): todo mob hostil (`isHostile()`), chefes incluidos.
- Modo `noboss`: hostis menos chefes (`isBoss()`), menos os lutadores acima e menos os mobs que chefes criam na luta
  (lacaios, ovos, clones): em `noboss` so recebe IA um hostil que esta no pool de hostis do diario (`MobPools`, que ja
  filtra lacaios de chefe) ou e um raider. A luta de chefe fica como no jogo. (Decisao do Claude.)
- Modo `withnpcs`: como `enemies`, mais todo `HumanMob` nao hostil (colonos, viajantes, NPCs de vila), incluindo
  colonos no grupo de aventura do jogador: eles lutam contra os hostis ao lado dele. (Decisao do Claude.)
- Bichos e animais nunca.

Sorteio: `SeedRandom` com chave `extraai:<stringID do mob>`, escolhendo entre as IAs marcadas **compativeis com
aquele mob**, em ordem fixa (por ID de string). Compatibilidade por classe/flags do mob, deterministica (Decisao do
Claude):
- IAs de movimento (`quantumhopper`, `runawaybull`, `strategiccoward`, `livingboomerang`, `slipperydancer`, `zigzag`,
  `steadyorbit`, `spiralorbit`, `brainsucker`, `hitandrun`) ficam fora para mobs que nao andam (ex.: corpo da Mutant
  Hydra) e cabecas de verme/corrente (`WormMobHead` e afins: a corrente esticaria).
- As outras servem para todos.
Assim todo mob elegivel ganha uma IA que faz algo. Funcao pura, entao o spoiler pode listar tudo. Nenhuma compativel
marcada = aquele mob fica sem IA extra.

## As 25 IAs

Valores sao padroes de partida; o construtor pode ajustar se ficarem injogaveis, e diz o que mudou. "Dano base" e o
dano medido por `MobDamageRandomizer` para o tipo do mob. "Aliados" = mobs do mesmo lado (hostis para hostis; NPCs
nao hostis para NPCs), nunca jogadores.

| ID | PT | EN | Comportamento |
|---|---|---|---|
| `quantumhopper` | Saltitante Quântico | Quantum Hopper | A cada ~6 s, teleporta para as costas do alvo (1-2 blocos atras). |
| `runawaybull` | Touro Desgovernado | Runaway Bull | A cada ~7 s, investida em linha reta rumo ao alvo, bem mais rapida, por ~0,6 s. |
| `strategiccoward` | Covarde Estratégico | Strategic Coward | Abaixo de 30% de vida, foge do alvo por ~4 s recuperando ~2% da vida por s; no maximo a cada 20 s. |
| `pebbleshower` | Chuva de Pedrinhas | Pebble Shower | A cada ~3 s, atira 1 projetil vanilla no alvo (dano ~50% do dano base). |
| `furiousfan` | Leque Furioso | Furious Fan | A cada ~5 s, 3 projeteis em leque (~40% do dano base cada). |
| `stoneskin` | Pele de Pedra | Stoneskin | Ao levar um acerto, ganha resistencia (buff vanilla) por ~3 s; recarga ~8 s. |
| `lastgasp` | Último Suspiro | Last Gasp | Abaixo de 50% de vida: +40% velocidade e +30% dano ate morrer. |
| `livingboomerang` | Bumerangue Vivo | Living Boomerang | A cada ~8 s, passa direto pelo alvo e volta em arco. |
| `slipperydancer` | Dançarino Esquivo | Slippery Dancer | Ao levar um acerto, pula ~1,5 bloco para o lado; recarga ~2 s. |
| `littlevampire` | Vampirinho | Little Vampire | Recupera ~30% do dano que causa. |
| `chillingtouch` | Toque Gelado | Chilling Touch | Seus acertos deixam o alvo lento (buff vanilla de lentidao) por ~2 s. |
| `shortfuse` | Pavio Curto | Short Fuse | Explode ao morrer (dano em area ~100% do dano base), sem destruir blocos nem objetos. |
| `shyghost` | Fantasma Tímido | Shy Ghost | Ao levar um acerto, fica invisivel por ~1,5 s; recarga ~6 s. Se mobs nao puderem ficar invisiveis no jogo, o construtor usa o efeito vanilla mais proximo e avisa. |
| `hyperactive` | Hiperativo | Hyperactive | +50% de velocidade enquanto em combate. |
| `zigzag` | Zigue-Zague | Zigzag | Ao se aproximar do alvo, costura de um lado para o outro. |
| `nurseoncall` | Enfermeiro de Plantão | Nurse on Call | A cada ~5 s, cura ~10% da vida maxima dos aliados num raio de ~5 blocos (nao a si mesmo). |
| `warcry` | Grito de Guerra | War Cry | Ao entrar em combate (e a cada ~15 s nele), aliados num raio de ~6 blocos ganham velocidade por ~6 s. |
| `blazingtrail` | Rastro Flamejante | Blazing Trail | Correndo em combate, deixa fogo no chao (evento vanilla, ~3 s) que fere quem o dono pode acertar; nao queima objetos. |
| `porcupine` | Porco-Espinho | Porcupine | Devolve ~25% do dano corpo a corpo que leva ao atacante. |
| `stubbornmule` | Teimoso como Mula | Stubborn as a Mule | Nao sofre empurrao (knockback 0). |
| `steadyorbit` | Órbita Padrão | Steady Orbit | Perto do alvo (~6 blocos), gira em volta dele num raio fixo de ~4 blocos por ~4 s, depois volta a IA original por ~3 s; repete. |
| `spiralorbit` | Órbita Espiral | Spiral Orbit | Gira em volta do alvo comecando a ~6 blocos e fechando o raio aos poucos ate ~1 bloco em ~5 s; depois IA original por ~3 s; repete. |
| `brainsucker` | Sugador de Cérebros | Brain Sucker | Ao chegar a ~1,5 bloco do alvo, gruda nele: acompanha a posicao do alvo a cada tick (por cima, sem colisao), causa ~25% do dano base a cada 0,5 s e deixa o alvo lento. Solta apos ~4 s, ao levar ~20% da vida maxima em dano enquanto grudado, ou se o alvo morrer/sair do nivel. Recarga ~6 s. O alvo e o da IA original: o jogador para inimigos; o hostil para NPCs. |
| `hitandrun` | Bate e Corre | Hit and Run | Depois de acertar o alvo, foge dele por ~2 s e volta. |
| `ninelives` | Sete Vidas | Nine Lives | Uma vez por mob: o golpe que o mataria o deixa com 1 de vida, cura 30% da vida maxima e o deixa invulneravel por ~1 s. |

## Settings

- `extraAI` (boolean, padrao `false`), `extraAIMode` (`enemies` padrao, `noboss`, `withnpcs`), `extraAIList` (IDs
  separados por virgula, padrao: os 25). Comentarios do cfg em portugues sem acento, como os outros (`1.3 - ...`).
- Independente de `mobSpawns` (vale com a troca de aparecimento desligada).
- `/srs` mostra e edita como as outras; README atualizado; `PacketSRSConfig` leva os campos novos (o construtor confere
  se o pacote ja e generico).

## Tela (aba 1)

Depois da lista 1.2:

```
1.3 - IAs extras
[ ] Dar a cada tipo de mob um comportamento extra sorteado
    Modo: [Para todos os inimigos v]      (Para todos os inimigos / Para todos exceto chefes / Para todos incluindo NPCs)
    [x] Saltitante Quântico   [x] Touro Desgovernado   ...  (25 caixas, habilitadas so com a opcao ligada)
```

Todo texto via `Lang.t(pt, en)`; a lista via `Lang.pairs` com linhas `{id, pt, en}`. Uma nota curta explica que NPCs
so usam a IA extra quando lutam, e contra quem eles ja atacam.

## Spoiler

Secao nova com o modo, as IAs marcadas e `mob -> IA` para cada mob elegivel conhecido (pools de hostis, chefes e,
em `withnpcs`, NPCs), ordenado por ID de string. Duas execucoes com a mesma seed dao o mesmo spoiler.

## Self test (`srs test`)

- Cada uma das 25 IAs, forcada num mob de teste hostil com um alvo no nivel de spawn: roda ticks e confere o efeito
  esperado (posicao mudou, buff presente, projetil/evento criado, vida, knockback 0, morte evitada uma vez, grudar e
  soltar), sem excecao.
- Um NPC (`HumanMob`) com um hostil por perto e um jogador/alvo amigavel: a IA extra so age contra o hostil.
- Elegibilidade: chefe e lutadores fora em `noboss`, lacaio de chefe fora em `noboss`, NPC so em `withnpcs`,
  segmento/pescoco nunca, bicho/animal nunca; mob parado ou cabeca de verme nunca sorteia IA de movimento.
- Sorteio deterministico: mesma seed, mesmo mapeamento.

## Nao objetivos

- Trocar, embrulhar ou editar a arvore de IA original.
- IAs que invocam mobs ou clones (criariam chefes duplicados, loot extra, lados confusos).
- Efeitos que movem o jogador a forca (a posicao do jogador e do cliente).
- Salvar estado da IA extra no mundo.

## Anti-objetivos

- Crash, travar mundo, ou NPC que para de trabalhar/dormir fora de combate.
- NPC ferindo jogador ou colono por causa da IA extra.
- Mob preso em parede ou fora do mapa por teleporte/investida.

## Para o construtor

Nomes de classes, o hook exato do tick, quais buffs, projeteis e eventos vanilla usar, ajuste fino dos numeros e o
criterio exato de "nao combatente" (listado no spoiler).
