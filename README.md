# Desafio Técnico Itaú — Autorizador de Transações

[![Build](../../actions/workflows/build.yml/badge.svg)](../../actions/workflows/build.yml)
[![Test & Coverage](../../actions/workflows/test.yml/badge.svg)](../../actions/workflows/test.yml)
[![Docker](../../actions/workflows/docker.yml/badge.svg)](../../actions/workflows/docker.yml)
[![CodeQL](../../actions/workflows/codeql.yml/badge.svg)](../../actions/workflows/codeql.yml)

Essa é a minha entrega pro desafio técnico do Itaú: uma API que inicializa contas via Kafka e
autoriza transações de crédito e débito, com o saldo persistido no DynamoDB.

**Stack:** Java 21, Spring Boot 4, DynamoDB (AWS SDK v2), Kafka via Spring Kafka (o broker real
é o Redpanda), Resilience4j, JUnit 5 com Mockito e ArchUnit, JaCoCo, Docker.

## O desafio

São duas partes. Na primeira, um sistema externo publica no tópico Kafka
`conta-bancaria-criada` toda vez que uma conta nova é aberta, e minha aplicação precisa
consumir isso e salvar a conta no DynamoDB com saldo zero.

```mermaid
flowchart LR
    Topic(["Kafka: conta-bancaria-criada"]) --> Consumer[Consome o evento]
    Consumer --> Valid{Mensagem válida?}
    Valid -->|Sim| DB[(DynamoDB: Accounts)]
    Valid -->|Não| Erro([Descarta / trata erro])
```

Na segunda parte, exponho um endpoint que autoriza transações de crédito e débito numa conta já
existente, e aprova ou recusa na hora:

```mermaid
flowchart LR
    Req([Nova transação]) --> Exists{Conta existe?}
    Exists -->|Não| Recusada([Recusada])
    Exists -->|Sim| Op{Crédito ou débito?}
    Op -->|Débito| Sub[Saldo atual menos o valor]
    Op -->|Crédito| Add[Saldo atual mais o valor]
    Sub --> Neg{Ficou negativo?}
    Neg -->|Sim| Recusada
    Neg -->|Não| Grava[Grava o novo saldo]
    Add --> Grava
    Grava --> Aprovada([Aprovada])
```

`POST /transactions/{transactionId}`, com o id vindo da própria URL:

```json
{
  "account_id": "5b19c8b6-0cc4-4c72-a989-0c2ee15fa975",
  "type": "CREDIT",
  "amount": { "value": 97.07, "currency": "BRL" }
}
```

E a resposta traz a transação processada junto com o saldo já atualizado da conta:

```json
{
  "transaction": {
    "id": "8e8ae808-b154-48b5-9f3e-553935cc4543",
    "type": "CREDIT",
    "amount": { "value": 97.07, "currency": "BRL" },
    "status": "SUCCEEDED",
    "timestamp": "2025-07-08T15:57:55-03:00"
  },
  "account": {
    "id": "5b19c8b6-0cc4-4c72-a989-0c2ee15fa975",
    "balance": { "amount": 183.12, "currency": "BRL" }
  }
}
```

O resto desse documento é sobre as decisões que tomei pra construir isso, principalmente nos
pontos onde o enunciado deixava espaço pra interpretação. Mantive a arquitetura hexagonal do
starter-kit (tem um teste de ArchUnit garantindo que ninguém quebra isso sem querer).

## Como rodar

```bash
make up      # sobe tudo: app, DynamoDB (com as tabelas Accounts e Transactions) e Redpanda
make kafka-topic-create NAME=conta-bancaria-criada
make kafka-produce-accounts-events TOPIC=conta-bancaria-criada COUNT=50
```

Pegue um `account_id` no DynamoDB Admin (http://localhost:8001) e chame a API:

```bash
curl -X POST "http://localhost:8080/transactions/$(uuidgen)" \
  -H 'Content-Type: application/json' \
  -d '{"account_id": "<id-de-uma-conta>", "type": "CREDIT", "amount": {"value": 97.07, "currency": "BRL"}}'
```

`make help` mostra o resto dos comandos disponíveis. O Redpanda Console
(http://localhost:8081) ajuda a ver o que caiu no dead-letter topic, se algo cair.

## Como testar

```bash
make test              # testes unitários + gate de cobertura (mínimo 90%), roda em container
make integration-test  # sobe a infra de verdade e roda os testes de integração
```

São 89 testes unitários e 12 de integração, com 95,8% de cobertura de instruções.

## Decisões

### Por que criei uma tabela de Transactions

O enunciado só pede pra persistir a conta no DynamoDB, não fala nada sobre guardar as
transações. Mas sem registrar cada transação em algum lugar, eu não tinha como responder duas
perguntas que o próprio desafio faz: o que acontece quando o mesmo request chega duas vezes, e
como garantir consistência quando dois débitos chegam ao mesmo tempo.

A tabela existe basicamente por um motivo: usar o `transactionId` que o cliente já manda na URL
como uma idempotency key de verdade, aplicando uma condição na escrita usando o `attribute_not_exists(transaction_id)`.
Isso também me deixou resolver a autorização inteira (gravar a transação e atualizar o saldo)
em uma única operação atômica com `TransactWriteItems`, o que resolve a concorrência. Além disso, ainda vira um
histórico de transações, mesmo não sendo pedido.

### Por que não usei sort key nem índice secundário

Todo acesso que a API faz é direto por uma chave única: grava ou lê uma conta pelo
`account_id`, grava ou lê uma transação pelo `transaction_id`. Não tem nenhuma feature no
desafio que peça uma consulta como: "lista as transações dessa conta" ou "todas as contas de tal
status". Tudo é escrita e leitura pontual, então colocar uma sort key ou um índice secundário
aqui seria complexidade que não iria ser usado.

| Tabela | Partition key | Sort key |
|-|-|-|
| `Accounts` | `account_id` | — |
| `Transactions` | `transaction_id` | — |

Se um dia o escopo pedisse algo como um extrato (`GET /accounts/{id}/transactions`), daria para
escalar para `PK=account_id` e `SK=timestamp#transaction_id` (ou um índice secundário
parecido). Nesse caso seria possível buscar as transações de uma conta já ordenadas por data, sem
a necessidade de varrer a tabela inteira.

Outro detalhe: como as duas partition keys são UUID, a distribuição das escritas entre as
partições já sai bem espalhada, sem concentrar tudo numa partição só, que é algo que importa
dado o volume alto que o enunciado menciona.

### Concorrência e idempotência

A autorização inteira acontece dentro de um único `TransactWriteItems`: grava a transação
(condicionado a ela não existir ainda) e atualiza o saldo (condicionado a conta existir, estar
ativa, ter a mesma moeda e, no caso de débito, ter saldo suficiente). Ou as duas coisas
acontecem, ou nenhuma acontece.

A parte mais importante pra concorrência é que o saldo nunca é lido primeiro pra depois ser
escrito de volta. A atualização vira `SET balance.amount = balance.amount - :value` dentro do
próprio `UpdateExpression`, e o Dynamo calcula isso em cima do valor que estiver lá no exato
momento da escrita. Como não existe uma leitura separada antes da escrita, não existe uma
janela de tempo em que esse valor pode ficar desatualizado, então não há risco de perder
uma atualização, mesmo sem usar lock nem campo de versão. Existe um teste de integração que
dispara 10 créditos ao mesmo tempo, na mesma conta e confere que o saldo final permanece correto.

Reenviar o mesmo `transactionId` cai na condição `attribute_not_exists` e falha. Nesse caso a
API busca a transação original na tabela e devolve o resultado dela, nunca os dados do request
repetido, que podem ter vindo diferentes do original.

### Por que adicionei um dead-letter topic

Por mais que não estivesse no desafio a implementação dessa DLT, a ideia por trás é simples: o
consumer confia que quem publica no tópico manda mensagens válidas, mas em produção isso nem
sempre é verdade. Um bug no sistema publicador, um campo faltando, um JSON quebrado, qualquer
coisa assim pode acontecer. Se uma mensagem dessas travar o consumer numa tentativa infinita,
ela para a fila inteira, e todas as contas que chegariam depois dela ficam esperando.

Então configurei um dead-letter topic com um comportamento diferente pra cada tipo de erro. Se
a mensagem é claramente inválida (JSON quebrado, status que não existe no enum, campo
obrigatório faltando), ela tenta só algumas poucas vezes e vai direto pro tópico de erro, sem
travar o resto da fila. Já se o erro parece ser da minha própria infraestrutura (o DynamoDB
fora do ar, por exemplo), o consumer insiste por bem mais tempo antes de desistir, porque nesse
caso a mensagem está certa, só a minha aplicação que está com um problema temporário.

### Por que adicionei observabilidade (métricas, health check e correlação de logs)

Isso também não tava pedido no desafio, então adicionei um básico:

O Actuator expõe `/actuator/health` e `/actuator/metrics`. O `docker-compose.yml` usa o
endpoint de liveness (`/actuator/health/liveness`) como healthcheck do container da aplicação,
então dá pra saber se ela subiu de verdade, não só se o processo Java está de pé.

Também criei um filtro (`RequestIdFilter`) que correlaciona os logs por request: ele lê o
header `X-Request-Id` (ou gera um UUID novo se o cliente não mandar nenhum), devolve esse id na
resposta, e coloca ele no MDC do SLF4J, pra aparecer em toda linha de log gerada durante aquele
request. Isso ajuda bastante a debugar em produção: se um cliente reporta um erro junto com o
id que recebeu na resposta, dá pra achar exatamente os logs daquela requisição específica no
meio de milhares de outras.

Por último, configurei um shutdown gracioso (`server.shutdown: graceful`, com um timeout). Isso
faz com que, ao reiniciar a aplicação (num deploy, por exemplo), requisições que já estavam em
andamento tenham chance de terminar antes do processo morrer, em vez de serem cortadas no meio.

### Por que recusa é 200, mas conta inexistente é 404

Saldo insuficiente, conta desativada ou moeda diferente, pra mim, são um resultado de negócio,
não um erro de protocolo. A requisição estava correta, só que a transação foi recusada
(`status: FAILED`, HTTP 200). É o mesmo comportamento de um autorizador de cartão de verdade.

Conta inexistente eu tratei diferente. O enunciado é meio confuso nesse ponto: o fluxograma
trata como uma recusa, mas o contrato de response exige um bloco `account` com saldo, e eu não
tenho como montar isso pra uma conta que não existe. Devolver saldo zero seria mentira, ia
parecer uma conta zerada de verdade. Preferi devolver 404 com um erro a inventar um dado.

Como a condição da escrita é composta (várias regras juntas), o Dynamo só me diz que "a
condição falhou", não qual parte dela falhou especificamente. Pra saber se foi conta
inexistente, desativada, com moeda errada ou com saldo insuficiente, uso
`ReturnValuesOnConditionCheckFailure.ALL_OLD`: o item como ele estava no momento da tentativa
volta junto da própria exceção, sem eu precisar fazer uma leitura extra pra descobrir.

### Resiliência

Apliquei três padrões, cada um resolvendo um problema diferente:

Um retry com jitter na autorização, só pra quando o erro é `TransactionConflict`. Isso acontece
quando duas escritas concorrentes acontecem no mesmo item e o próprio Dynamo cancela uma delas
pra evitar um deadlock, não é um erro de negócio. Repetir é seguro porque a idempotência já
impede que a transação seja aplicada duas vezes.

Um circuit breaker nas chamadas ao Dynamo, contando só `SdkClientException`. Um erro de negócio
(saldo insuficiente, por exemplo) nunca abre o circuito, só uma falha real de infraestrutura. Se
a dependência cair, prefiro responder 503 na hora do que segurar threads esperando um timeout.

E o dead-letter topic do Kafka, já explicado acima.

### Premissas que assumi

O enunciado não especifica tudo, então documentei o que decidi por conta própria:

| Premissa | Decisão | Por quê |
|-|-|-|
| Moeda das contas | fixei em `BRL` | o payload de criação de conta não traz moeda nenhuma |
| Conta `DISABLED` chegando pelo Kafka | persisto do mesmo jeito | não existe tópico de atualização de conta, descartar seria uma perda definitiva |
| Transação numa conta `DISABLED` | recuso | o enunciado só fala em "conta existente", assumi que desativada não conta |
| Moeda da transação diferente da conta | recuso | converter moeda ficou fora do escopo |
| Motivo da recusa | só vai pro log, não pra resposta | o contrato de response não previa esse campo |

## O que ficou de fora

Pesquisando um pouco sobre como sistemas bancários de verdade costumam resolver esses
problemas, apareceram algumas ideias que eu gostaria de ter implementado com mais tempo.

A que mais me chamou atenção foi o **ledger append-only**: em vez de guardar o saldo como um
campo que eu sobrescrevo a cada transação, guardar cada crédito ou débito como um registro
imutável, e calcular o saldo somando esses registros. É um padrão interessante,
porque vira uma fonte de verdade auditável: dá pra reconstruir o saldo em qualquer ponto do
passado, reprocessar em caso de bug, provar exatamente o que aconteceu numa conta. Não
implementei porque isso muda a leitura de saldo de uma operação simples pra uma agregação, e ia
exigir bem mais tempo.

Também não guardo as transações recusadas. Hoje, se uma transação é recusada, o
`TransactWriteItems` cancela tudo e nada é gravado. Registrar isso exigiria uma escrita
separada e complicaria a idempotência, porque uma transação `FAILED` já gravada faria um
reenvio legítimo do mesmo `transactionId` parecer uma duplicata.

O motivo da recusa (saldo insuficiente, conta desativada, moeda errada) já existe internamente
e vai pro log, mas não coloquei ele na resposta porque o contrato não previa esse campo. Em
produção eu exporia isso, no formato de um código curto tipo `INSUFFICIENT_FUNDS`
utilizando algum campo como `declined_reason`.

O consumer do Kafka roda numa única thread hoje, porque o tópico só tem uma partição no
ambiente local. Com mais partições (o ideal seria particionar por `accountId`, pra manter a
ordem dentro da mesma conta), valeria configurar concorrência no listener pra processar mais
rápido.

Não coloquei um timeout explícito no client do DynamoDB. Isso complementaria o circuit
breaker, limitando quanto tempo uma thread fica presa numa chamada lenta antes mesmo do
circuito abrir.

Por fim, alguns números de resiliência estão fixos no código, não expostos como variável de
ambiente: o backoff do Kafka (`FixedBackOff`/`ExponentialBackOff` no `KafkaConfig`) e os
parâmetros do `@Retryable` na autorização (`maxRetries`, `delay`, `jitter`, `multiplier`). Não
parametrizei porque, sendo sincero, esses valores vieram de uma estimativa, não de uma
métrica real de produção. Com mais tempo eu exporia isso como propriedade: pensando num
deploy futuro em Kubernetes, isso significaria poder ajustar o comportamento de retry por
diferentes ambientes só mudando um `ConfigMap`, sem precisar rebuildar e re-deployar a imagem.