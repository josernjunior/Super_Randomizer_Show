# Tela de configuracao: aba 20 "Exceções" e aba PD "Pré-Definições"

## Intencao

O jogador quer escolher rapido o quanto o randomizer pesa e o quanto ele baguna, sem mexer em ~150 opcoes, e
quer guardar as proprias configuracoes para voltar a elas. A tela ganha pre-definicoes prontas (dificuldade e caos)
e 7 espacos de save.

## Decisoes do usuario

- A aba "Avançado" vira uma aba numerada: mostra "20" e, com o mouse em cima, "Exceções" ("Exceptions" em ingles).
  O conteudo nao muda (spoiler, mobs e itens que nunca trocam).
- Aba nova "PD" (dica "Pré-Definições", "Presets" em ingles), a PRIMEIRA aba (a que aparece ao abrir); as demais mantem os numeros 1 a 20.
- A pre-definicao escolhida (a que bate com a tela) fica com o botao destacado (verde). Pocao gratis e Almas garantidas: ligadas de "Tranquila" a "Severa"; desligadas de "Implacavel" a "Divina". "Brutal" virou "Ultimato" / "Ultimatum".
- Save: arquivo temporario removido se a gravacao falhar (e sobras apagadas ao abrir); espacos fora de 1..7 sao recusados; Apagar desativado em espaco vazio e a confirmacao cita o nome.
- A tela fica larga o suficiente para as 21 abas numeradas caberem com folga.
- **10 pre-definicoes de dificuldade**, com nomes serios, que mudam **so as opcoes de desafio** e mantem visuais, sons,
  traducoes (e o resto).
- **Outras pre-definicoes de caos**, que mudam **tudo**, ate deixar o jogo completamente caotico.
- Clicar numa pre-definicao abre uma confirmacao que pergunta se quer salvar a configuracao atual antes.
- **7 espacos de save** das configuracoes (um menu de save).
- Posicionamento, cliques e janelas como o Claude propos (abaixo).

## Tela

- `WIDTH` da tela passa de 700 para 760 e a aba numerada de 31 para 33 px: 21 x 33 + 20 x 2 = 733 px, dentro dos 752
  uteis. Todas as abas viram numeradas (nao sobra aba de largura livre).
- Aba PD, de cima para baixo (rolavel, como as outras):
  - **"Dificuldades"** (nota curta: "mudam só as opções de desafio; visuais, sons, traduções e o resto ficam"): 10
    botoes em duas colunas, cada um com o nome e um resumo de uma linha.
  - **"Caos"** (nota: "mudam tudo, menos a seed, o spoiler, as exceções e a dificuldade escolhida; dá para combinar um caos e uma dificuldade em qualquer ordem"):
    5 botoes, com resumo.
  - **"Configurações salvas"**: 7 linhas "Espaço N — <nome> (<data e hora>)" ou "Espaço N — vazio", cada uma com
    os botoes "Salvar aqui", "Carregar" e "Apagar" (Carregar e Apagar desativados num espaco vazio).
- Clicar numa pre-definicao: janela de confirmacao "Aplicar <nome>? <o que muda>." com tres botoes:
  "Salvar antes" (abre a escolha do espaco: as 7 linhas so com "Salvar aqui"; depois de salvar, aplica),
  "Aplicar sem salvar" e "Cancelar".
- "Salvar aqui" num espaco ocupado pede confirmacao de sobrescrever; "Apagar" pede confirmacao; "Carregar" avisa se
  ha mudancas nao salvas na tela (as que o botao Salvar gravaria) e substitui tudo, menos a seed.
- Aplicar ou carregar so muda a copia em edicao, como o resto da tela: a mensagem de status lembra de clicar em
  Salvar e reiniciar. A seed nunca muda por pre-definicao nem por save carregado.
- Todo texto via `Lang.t(pt, en)`; pt com acento.

## Pre-definicoes de dificuldade (so desafio)

Mudam so estas opcoes (o "conjunto de desafio"); todo o resto da configuracao fica como esta:

- Dano de inimigos e chefes (`enemyDamage`, `bossDamage`: ligados, modo `preswap`, min/max).
- Vida de inimigos e chefes (`enemyHealth`, `bossHealth`: ligados, modo `preswap`, min/max).
- Defesa de inimigos e chefes (`enemyArmor`, `bossArmor`: ligados, modo `preswap`, min/max).
- Empurrao de inimigos e chefes (`enemyKnockback`, `bossKnockback`: ligados, modo `preswap`, min/max).
- Dano das armas do jogador (`weaponDamage`: ligado, modo `multiplier`, min/max).
- IAs extras (`extraAI`, `extraAIMode`; a lista `extraAIList` volta ao padrao, as 25).
- Quantidade dos drops (`dropQuantities`: ligado, min/max).
- Precos das lojas (`shopPrices`: ligado, min/max).
- Ajudas de progresso: `recipesFreeRevivalPotion`, `dragonSoulsDrops`.

Tabela (nomes pt / en; "a–b" e o par min–max):

| # | Nome | Dano inim./chefe | Vida inim./chefe | Defesa | Empurrao recebido | Armas do jogador | IA extra | Drops | Precos | Pocao gratis | Almas garantidas |
|---|---|---|---|---|---|---|---|---|---|---|---|
| 1 | Tranquila / Tranquil | 0,3–0,4 | 0,5–0,7 | 0,5–0,7 | 1,3–1,6 | 1,3–2,0 | nao | 1,5–3,0 | 0,4–0,7 | sim | sim |
| 2 | Leve / Light | 0,4–0,5 | 0,6–0,8 | 0,6–0,8 | 1,2–1,4 | 1,2–1,8 | nao | 1,2–2,8 | 0,5–0,8 | sim | sim |
| 3 | Branda / Mild | 0,5–0,6 | 0,7–0,9 | 0,7–0,9 | 1,0–1,3 | 1,0–1,8 | nao | 0,8–2,5 | 0,6–1,0 | sim | sim |
| 4 | Equilibrado / Balanced | 0,6–0,8 | 0,8–1,2 | 0,8–1,2 | 0,8–1,2 | 0,8–1,8 | nao | 0,4–2,5 | desligados (0,5–1,5) | sim | sim |
| 5 | Firme / Firm | 0,8–1,0 | 0,9–1,3 | 0,9–1,3 | 0,8–1,1 | 0,8–1,4 | `noboss` | 0,4–2,0 | 0,9–1,4 | sim | sim |
| 6 | Árduo / Arduous | 1,0–1,3 | 1,0–1,5 | 1,0–1,5 | 0,7–1,0 | 0,7–1,3 | inimigos e chefes (`enemies`) | 0,4–1,6 | 1,0–1,6 | sim | sim |
| 7 | Severa / Severe | 1,2–1,6 | 1,2–1,8 | 1,1–1,7 | 0,6–0,9 | 0,7–1,2 | `enemies` | 0,4–1,4 | 1,2–1,8 | sim | sim |
| 8 | Implacável / Relentless | 1,4–1,9 | 1,4–2,1 | 1,3–2,0 | 0,5–0,8 | 0,6–1,1 | `enemies` | 0,3–1,2 | 1,4–2,2 | nao | nao |
| 9 | Ultimato / Ultimatum | 1,6–2,3 | 1,7–2,5 | 1,5–2,3 | 0,4–0,7 | 0,6–1,0 | `enemies` | 0,3–1,0 | 1,6–2,6 | nao | nao |
| 10 | Divina / Divine | 2,0–3,0 | 2,0–3,0 | 1,8–2,8 | 0,2–0,5 | 0,5–0,9 | `enemies` | 0,2–0,8 | 2,0–3,0 | nao | nao |

(Decisao do Claude: as faixas crescem de forma regular; "Branda" fica perto do padrao atual do mod.) O construtor
confere, no codigo de `MobDamageRandomizer`/`MobHealthRandomizer`/`MobStatRandomizer`, como min/max agem no modo
`preswap` (se multiplicam por cima do valor do mob original) e, se nao agirem, usa o modo que faz a faixa valer, sem
mudar a tabela; o resumo de cada botao diz o que de fato muda. Limites dos sliders da tela sao respeitados (um valor
fora do limite de um slider e um erro da tabela, a corrigir na implementacao, avisando).

Confirmado no codigo: em `preswap`, o multiplicador min–max vale para todo mob do grupo, inclusive os que nao
trocaram de lugar ("nao trocou de lugar, multiplicador x..."); entao as dificuldades funcionam com a troca de mobs
desligada.

**Quando uma configuracao "bate" com uma pre-definicao** (para o nome automatico): compara-se exatamente o conjunto
de desafio acima (ligados, modos, IA extra e lista, ajudas de progresso), com os min/max arredondados ao passo do
slider (0,05) antes de comparar. Para um caos, compara-se toda a configuracao menos `seed`, `excludeMobs`,
`excludeItems`, `spoilerLog` e o conjunto de desafio. (Decisao do Claude.)

## Pre-definicoes de caos (mudam tudo)

Partem do padrao do mod (`new SRSSettings()`), mantem a seed, `excludeMobs`, `excludeItems` e `spoilerLog`, e poem o
conjunto de desafio como estava (ver "Decisao: caos e dificuldade independentes"). Do mais calmo ao mais caotico:

| # | Nome | O que liga (alem do padrao) |
|---|---|---|
| 1 | Ordem / Order | Quase nada trocado: so aparecimento de mobs (sem chefes), drops por grupo, sem visuais, sons, traducoes, receitas, projeteis, recompensas, pesca e mundo. |
| 2 | Variação / Variation | Mobs, drops, lojas, equipamentos, visuais e sons: o padrao do mod (o que "Restaurar padrão" carrega); com o desafio Equilibrado do padrao, os dois botoes (Variação e Equilibrado) ficam verdes por padrao. |
| 3 | Desordem / Disorder | Receitas 50% na mesma estacao, lojas por NPC, visuais em todos os grupos, sons com rotacao, mundo `respectful`, IA extra `noboss`, traducoes `entries`. |
| 4 | Turbulência / Turbulence | Drops `all`, receitas 100%, visuais modo `any` com rotacao e Troca Bugada, traducoes `words`, projeteis com velocidade, mundo `category` com Dungeon, recompensas e pesca `all`, troca de biomas nao. |
| 5 | Caos Absoluto / Absolute Chaos | Tudo no maximo: drops `all` com todos os grupos, receitas 100% em qualquer estacao, lojas por NPC com precos, visuais `anyresize` em todas as pastas e grupos com Troca Bugada e rotacao, traducoes `wordsall`, todos os sons com rotacao, projeteis com velocidade, IA extra `withnpcs` com as 25, equipamentos (efeitos `all`, bonus `swap`), recompensas e pesca `all`, mundo `allbiomes` (Troca de Todos os Biomas). |

Um caos substitui tudo, inclusive as listas escolhidas pelo jogador (chefes e NPCs que trocam, pastas de visuais,
grupos de drops, lista de IAs extras): por isso a confirmacao oferece salvar antes. Opcao nao citada na linha de um
caos fica no valor padrao do mod. (Decisao do Claude: 5 niveis; o nivel 2 e o padrao para ter um ponto de referencia.) O construtor completa cada
linha opcao por opcao (toda opcao do `SRSSettings` tem um valor definido em cada caos) e escreve no spoiler/README
qual caos/dificuldade existe.

## Espacos de save

- 7 arquivos ao lado do cfg do mod: `<pasta do cfg>/josezito.srs-save<N>.cfg` (N de 1 a 7), no mesmo formato do
  `toScript`/`applyScript` das settings, mais o nome e a data.
- Nome automatico: se o conjunto de desafio bate exatamente com uma dificuldade, "<dificuldade>"; se tudo bate com um
  caos (fora seed e excecoes), "<caos>"; se bate com os dois, "<caos> + <dificuldade>"; senao "Personalizada" /
  "Custom". Data e hora locais no formato curto.
- Salvar grava a copia em edicao da tela (com o que esta digitado nos campos de texto). Carregar aplica o arquivo
  sobre a copia em edicao, mantendo a seed atual. Um arquivo ilegivel aparece como "Espaço N — ilegível" e so
  permite Apagar ou Salvar aqui. Um save de outra versao do mod, com chaves a mais ou a menos, carrega normalmente: as
  chaves que faltam ficam com o valor padrao (`applyScript`). Os saves sao por instalacao (pasta do cfg), nao por
  mundo.

## Nao objetivos

- Pre-definicoes nao mudam a seed nem salvam/reiniciam sozinhas.
- Nada muda no `/srs` nem no multiplayer (o servidor continua mandando as proprias settings).
- Sem nomes de save escolhidos pelo jogador (nome automatico).

## Anti-objetivos

- Uma dificuldade mexer em visuais, sons, traducoes ou em qualquer opcao fora do conjunto de desafio.
- Perder a configuracao do jogador sem confirmacao (sobrescrever, apagar, carregar ou aplicar sem aviso).
- Abas que nao cabem ou se sobrepoem.
- Um save corrompido travar a tela.

## Para o construtor

Como representar as pre-definicoes no codigo (uma classe de dados com as tabelas), os valores exatos das opcoes nao
listadas em cada caos, o texto dos resumos dos botoes, onde a tela guarda "qual pre-definicao bate", e o layout fino
(alturas, espacamentos). A tela so pode ser vista no cliente real; a logica (aplicar, salvar, carregar, nome
automatico) deve ser testavel sem interface.

## Decisao: o padrao do mod e "Variação + Equilibrado"

O padrao do mod (`new SRSSettings()`) passa a ser exatamente Variação + Equilibrado, entao os dois botoes aparecem em
verde numa instalacao nova e depois de "Restaurar padrão". "Equilibrado" (d4) e igual aos valores padrao dos campos de
desafio (dano 0,6–0,8, vida/defesa/empurrao 0,8–1,2, armas 0,8–1,8, drops 0,4–2,5, IA extra e precos desligados com
precos 0,5–1,5, pocao gratis ligada) e a escada foi reajustada: dano d1 0,3–0,4, d2 0,4–0,5, d3 0,5–0,6, d5 0,8–1,0,
d6 1,0–1,3; drops d5 0,4–2,0. A IA extra `noboss` passa a comecar em "Firme". Unico padrao que muda: `dragonSoulsDrops`
vira `true` (Almas garantidas ligadas de "Tranquila" a "Severa", desligadas de "Implacável" a "Divina"). cfgs
antigos mantem o proprio valor.

## Decisao: caos e dificuldade independentes

Decisao do usuario: mudar o caos nao pode interferir na dificuldade escolhida, nem o contrario. Um caos nao escreve nenhum
campo do conjunto de desafio (guarda os do jogador, como a seed, as excecoes e o spoiler) e nao aplica mais o "Equilibrado".
O reconhecimento de um caos ignora o conjunto de desafio, sem caso especial para o Variação: depois de Variação + outra
dificuldade os dois botoes continuam verdes e o nome continua "Variação + <dificuldade>". Um caos e uma dificuldade dao o
mesmo resultado em qualquer ordem. Uma dificuldade so mexe no conjunto de desafio e o reconhecimento dela ignora tudo fora dele.

## Decisao: visuais do padrao (Variação)

O padrao do mod nos visuais passa a ser so a pasta `mobs` ("Mobs e NPCs"), com `visuals`, Troca Bugada Divertida e Rotacao
ligadas (nenhuma outra caixa da aba vem marcada). Os caos 3 a 5 mantem todas as pastas e grupos (`ALL_VISUAL_FOLDERS`,
definido explicitamente). A migracao de um cfg antigo sem `visualMode` com `mobs,projectiles` continua levando a todas as caixas
(o que aquela versao fazia); cfgs que ja tem `visualFolders` salvo nao mudam.
