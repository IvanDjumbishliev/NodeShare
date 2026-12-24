# Защита на проекта NodeShare

Кратък справочник за демонстрация и архитектурна защита на **NodeShare** (V1 backend, PostgreSQL, REST API).

---

## 1. Последователност за демонстрация (`curl` + `jq`)

Подгответе `.env` по [README](README.md#configuration) и стартирайте стека в отделен терминал с примерния начален кредит (`NODESHARE_BILLING_SIGNUP_CREDIT=100.00` в `.env`):

```bash
docker compose up --build
```

### 1.1 Основен сценарий (от `README.md`)

```bash
set -euo pipefail

API=http://localhost:8080/api
EMAIL="demo-$(date +%s)@nodeshare.local"
CREDENTIALS=$(jq -n --arg email "$EMAIL" --arg password 'DemoPassword123!' \
  '{email: $email, password: $password}')

# 1. Регистрация и вход (JWT Bearer токен)
curl -fsS "$API/auth/register" -H 'Content-Type: application/json' -d "$CREDENTIALS" | jq
TOKEN=$(curl -fsS "$API/auth/login" -H 'Content-Type: application/json' -d "$CREDENTIALS" \
  | jq -er '.accessToken')
AUTH="Authorization: Bearer $TOKEN"

# 2. Регистрация на възел и публикуване на оферта
NODE_ID=$(curl -fsS "$API/nodes" -H "$AUTH" -H 'Content-Type: application/json' \
  -d '{"cpuUnits":8,"ramMb":16384,"diskGb":200}' | jq -er '.id')

OFFER_ID=$(jq -n --argjson nodeId "$NODE_ID" \
  '{nodeId: $nodeId, serviceType: "CONTAINER", hourlyRate: 2.50, maxCpu: 4, maxRamMb: 8192, maxDiskGb: 100}' \
  | curl -fsS "$API/offers" -H "$AUTH" -H 'Content-Type: application/json' -d @- | jq -er '.id')

# 3. Търсене и препоръка със стратегия CHEAPEST
curl -fsS "$API/offers?serviceType=CONTAINER" | jq
curl -fsS "$API/offers/recommendation?serviceType=CONTAINER&cpu=2&ramMb=2048&diskGb=20&strategy=CHEAPEST" | jq

# 4. Наемане, преглед, прекратяване и проверка на освободения капацитет
RENTAL_ID=$(jq -n --argjson offerId "$OFFER_ID" \
  '{offerId: $offerId, serviceType: "CONTAINER", cpu: 2, ramMb: 2048, diskGb: 20, durationMinutes: 60}' \
  | curl -fsS "$API/rentals" -H "$AUTH" -H 'Content-Type: application/json' -d @- | jq -er '.id')

curl -fsS "$API/rentals" -H "$AUTH" | jq
curl -fsS -X POST "$API/rentals/$RENTAL_ID/terminate" -H "$AUTH" | jq
curl -fsS "$API/nodes" -H "$AUTH" | jq
```

### 1.2 Допълнение: `BEST_FIT` и отказ при `OFFLINE` възел

```bash
# Препоръка и автоматично наемане със стратегия BEST_FIT (без подаване на offerId)
curl -fsS "$API/offers/recommendation?serviceType=CONTAINER&cpu=2&ramMb=2048&diskGb=20&strategy=BEST_FIT" | jq

BEST_FIT_RENTAL_ID=$(jq -n \
  '{strategy: "BEST_FIT", serviceType: "CONTAINER", cpu: 2, ramMb: 2048, diskGb: 20, durationMinutes: 60}' \
  | curl -fsS "$API/rentals" -H "$AUTH" -H 'Content-Type: application/json' -d @- | jq -er '.id')

curl -fsS -X POST "$API/rentals/$BEST_FIT_RENTAL_ID/terminate" -H "$AUTH" | jq

# Преминаване на възела в OFFLINE и проверка на отказа
curl -fsS -X PATCH "$API/nodes/$NODE_ID" -H "$AUTH" -H 'Content-Type: application/json' \
  -d '{"status":"OFFLINE"}' | jq

# Препоръката връща 409 само ако няма друга подходяща оферта.
# Директната резервация на тази оферта връща 409.
curl -i -sS "$API/offers/recommendation?serviceType=CONTAINER&cpu=2&ramMb=2048&diskGb=20&strategy=BEST_FIT"
jq -n --argjson offerId "$OFFER_ID" \
  '{offerId: $offerId, serviceType: "CONTAINER", cpu: 2, ramMb: 2048, diskGb: 20, durationMinutes: 60}' \
  | curl -i -sS "$API/rentals" -H "$AUTH" -H 'Content-Type: application/json' -d @-
```

---

## 2. Архитектура, Strategy и Adapter

- **Слоест модулен монолит:**
  - `presentation` (`NodeController`, `OfferController`, `RentalController`, `GlobalExceptionHandler`, DTO-та): HTTP валидация и преобразуване на домейн грешки в HTTP кодове (`400`, `401`, `403`, `404`, `409`).
  - `application` (`MarketplaceService`, `RentalService`, `RentalTransactions`, `BillingService`): оркестрация на сценариите и транзакциите през домейн портове.
  - `domain` (`Node`, `Offer`, `Rental`, `User`, `Transaction`, `ResourceVector`, `domain/allocation`, `domain/repository`): чисти бизнес правила и интерфейси без зависимост от Spring/JPA.
  - `infrastructure` (`persistence/adapter`, `SimulatedComputeProvider`, `SecurityConfig`): PostgreSQL/Flyway/JPA адаптери, симулатор, BCrypt и JWT проверка чрез Spring Security преди контролерите.

- **Strategy (`AllocationStrategy`):**
  - `OfferEligibilityPolicy.filterEligible` отделя филтрирането: възелът да е `ONLINE`, офертата да е активна, `ServiceType` да съвпада, ресурсите да влизат в лимита на офертата и свободния капацитет на възела, и цената да не надвишава `maxHourlyRate`.
  - `CheapestStrategy` избира най-ниската `hourlyRate` (при равенство — по-малко `offer.id()`).
  - `BestFitStrategy` минимизира средното относително неизползвано пространство `(available - requested) / requested` по активните измерения (точност 8 знака, `HALF_UP`; при равенство — по-ниска `hourlyRate`, после `offer.id()`).
  - `MarketplaceService` събира всички `AllocationStrategy` bean-ове в `Map<AllocationStrategyType, AllocationStrategy>`, така че нови стратегии се добавят без промяна в `RentalService`.

- **Adapter (`ComputeProvider` и repository адаптери):**
  - `ComputeProvider` (`application/port`) дефинира `provision(Rental)` и `release(InstanceRef)`.
  - `SimulatedComputeProvider` адаптира този порт към in-memory симулатор (`sim-<rentalId>-<uuid>`), без детайли за runtime-а да изтичат в домейна/услугите (аналогично на евентуален `DockerComputeProvider`).
  - JPA адаптерите (`NodeRepositoryAdapter`, `UserRepositoryAdapter` и др.) адаптират домейн интерфейсите към Spring Data JPA и `EntityManager`.

---

## 3. Заключване `node → user`, атомарно таксуване и rollback

- **Ред на заключване (`node → user`):**
  В `RentalTransactions.reserve(...)` първо се извлича `nodeId` по `offerId` и се заключва редът в `nodes` чрез `lockNode(nodeId)` → `nodes.findByIdForUpdate(nodeId)` (`PersistenceSupport.findFreshForUpdate` с `LockModeType.PESSIMISTIC_WRITE`), а едва след това се заключва потребителят с `users.findByIdForUpdate(customerId)`. Този фиксиран ред намалява риска от deadlock при конкурентни резервации, а операциите по промяна на възел/оферта (`MarketplaceService`) и освобождаване (`RentalTransactions.release`, ред `node → rental`) също взимат първо заключването на възела.

- **Атомарно таксуване и rollback:**
  Целият `RentalTransactions.reserve(...)` е в една `@Transactional` ACID транзакция:
  1. Под `PESSIMISTIC_WRITE` заключване `requireAvailable(...)` повторно проверява `node.isOnline()`, лимитите на офертата и свободния капацитет спрямо `rentals.sumActiveAllocationsByNodeId(node.id())`.
  2. `BillingService.chargeFor` изчислява предплатената сума (`hourlyRate * durationMinutes / 60`, `HALF_UP`, 2 знака), а `customer.debit(charge)` хвърля `InsufficientBalanceException` (`409 Conflict`) при недостатъчен баланс преди запис в базата.
  3. Записват се `Rental` (`ACTIVE`), обновеният баланс на `User` и `Transaction` (`CHARGE`, с уникален индекс `(rental_id, type)`).
  4. Извиква се `compute.provision(rental)` и се регистрира `TransactionSynchronization.afterCompletion`: при `STATUS_ROLLED_BACK` се извиква `releaseInstance(instance)`, за да не остане „висяща“ симулирана инстанция при откат на БД транзакцията. Необработено runtime изключение води до rollback на цялата транзакция без частичен наем или удържана сума.

---

## 4. What-if въпрос

**Въпрос:** *Какво става, ако две конкурентни заявки за наем пристигнат едновременно за последния свободен капацитет на един и същи възел?*

**Отговор:** И двете транзакции опитват да заключат същия ред в `nodes` с `PESSIMISTIC_WRITE` (`lockNode(nodeId)`). Базата сериализира достъпа: първата транзакция прочита актуалната сума на активните наеми, минава `requireAvailable`, удържа баланса, записва `ACTIVE` наем и комитва. Едва след комита втората транзакция получава заключването (с `entityManager.refresh`), вижда вече намаления свободен капацитет в `sumActiveAllocationsByNodeId`, проваля се в `requireAvailable` с `InsufficientCapacityException` (`HTTP 409 Conflict`) и прави rollback без да таксува втория клиент.
