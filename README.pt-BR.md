<p align="right">
  <a href="./README.md">English</a> | <strong>Português (BR)</strong>
</p>

# Spring Product API

API REST containerizada e painel web para gerenciamento de catálogo de produtos, construída com **Java 25 LTS**, **Spring Boot 4.2**, **PostgreSQL 16**, **Flyway** e **autenticação JWT stateless** com controle de acesso por perfil (`USER` / `ADMIN`).

Projetada para ser **100% agnóstica de nuvem**: um único contrato de variáveis de ambiente funciona de forma idêntica em desenvolvimento local, Docker Compose e qualquer provedor de nuvem com suporte a Docker.

## Funcionalidades

- **Autenticação JWT Stateless e RBAC:** cadastro de usuários (`POST /api/auth/register`, sempre criado como `USER` com senha em hash BCrypt), login (`POST /api/auth/login`) e controle de permissões (`DELETE` restrito a `ADMIN`).
- **CRUD Completo de Produtos:** listagem paginada com ordenação e filtro por nome case-insensitive (`GET`), busca por ID (`GET/{id}`), criação (`POST`), atualização completa (`PUT`), atualização parcial (`PATCH`) e exclusão (`DELETE`).
- **Precisão Monetária:** preços armazenados como `NUMERIC(12, 2)` no PostgreSQL e tratados com `BigDecimal` e Jakarta Bean Validation.
- **Respostas de Erro Padronizadas:** contrato JSON único (`ErrorResponse`) tanto nos controllers (`@RestControllerAdvice`) quanto no Spring Security (`401` / `403`).
- **Migrações Versionadas:** banco gerenciado com Flyway (`V1__init_schema.sql`) e Hibernate em modo `ddl-auto=validate`. O banco sempre inicia limpo, sem contas de teste fixas no código.
- **Painel Web:** interface embutida com Thymeleaf (`/login` e `/`) com CRUD completo, `PUT`/`PATCH`, paginação, busca, retorno visual de RBAC e histórico de requisições HTTP.
- **Imagem Docker Pronta para Produção:** build multi-stage com cache de dependências Maven, usuário não-root, limite de memória ajustado a containers (`-XX:MaxRAMPercentage=75.0`) e `HEALTHCHECK` em `GET /health`.
- **Suíte de Testes em 3 Níveis:** testes unitários/slice (JUnit 5 + Mockito + MockMvc), integração contra PostgreSQL 16 real (Testcontainers) e script E2E sobre o Docker Compose.

## Stack Tecnológica

| Camada | Tecnologia |
|---|---|
| Linguagem e Framework | Java 25 LTS, Spring Boot 4.2.1, Maven |
| Segurança | Spring Security (stateless), JWT (`jjwt 0.12.6`), BCrypt |
| Persistência | Spring Data JPA, Hibernate (`validate`), PostgreSQL 16, Flyway |
| Frontend | Thymeleaf, HTML/CSS/JS puro |
| Containerização | Docker multi-stage (`eclipse-temurin:25-*-alpine`), Docker Compose |
| Testes | JUnit 5, Mockito, MockMvc, Testcontainers 2 (`postgres:16-alpine`), script PowerShell E2E |

## Endpoints da API

| Método | Rota | Acesso | Descrição |
|---|---|---|---|
| `GET` | `/health` | Público | Verificação leve de disponibilidade (`{"status":"UP"}`) |
| `GET` | `/`, `/login` | Público | Painel web e tela de login/cadastro |
| `POST` | `/api/auth/register` | Público | Cadastra nova conta `USER` (`201 Created`) |
| `POST` | `/api/auth/login` | Público | Autentica e retorna o Bearer JWT (`200 OK`) |
| `GET` | `/api/products` | Autenticado | Lista paginada (`?page=0&size=10&sort=id,asc&name=...`) |
| `GET` | `/api/products/{id}` | Autenticado | Busca um produto por ID (`200 OK` / `404`) |
| `POST` | `/api/products` | Autenticado | Cria um produto (`201 Created` + header `Location`) |
| `PUT` | `/api/products/{id}` | Autenticado | Substitui todos os campos de um produto (`200 OK`) |
| `PATCH` | `/api/products/{id}` | Autenticado | Atualiza parcialmente apenas os campos enviados (`200 OK`) |
| `DELETE` | `/api/products/{id}` | `ADMIN` | Remove um produto (`204 No Content` / `403` para `USER`) |

### Formato Padrão de Erro

```json
{
  "timestamp": "2026-12-22T12:00:00Z",
  "status": 400,
  "error": "Bad Request",
  "message": "Validation failed",
  "path": "/api/products",
  "fieldErrors": {
    "price": "Price must be greater than zero"
  }
}
```
*O campo `fieldErrors` aparece apenas em falhas de validação `400`.*

## Variáveis de Ambiente

Um único contrato canônico é usado em `application.properties`, `compose.yaml`, `.env.example` e em qualquer provedor na nuvem:

| Variável | Obrigatória em Prod | Padrão local | Descrição |
|---|---|---|---|
| `PORT` | Não (geralmente injetada pela nuvem) | `8080` | Porta HTTP do servidor |
| `DB_URL` | Sim | `jdbc:postgresql://localhost:5432/appdb` | URL JDBC completa (na nuvem, inclua `?sslmode=require`) |
| `DB_USER` | Sim | `appuser` | Usuário do PostgreSQL |
| `DB_PASSWORD` | Sim | `apppass` | Senha do PostgreSQL |
| `JWT_SECRET` | Sim (>= 32 bytes) | padrão de dev | Chave secreta HMAC-SHA256 para assinar tokens |
| `JWT_EXPIRATION_MINUTES` | Não | `60` | Tempo de validade do JWT em minutos |

> Nunca versione arquivos `.env` reais nem segredos de produção. Use `.env.example` como referência.

## Como Rodar Localmente

### Opção A — 100% via Docker Compose (não precisa de Java nem PostgreSQL instalados)

```powershell
docker compose up --build -d
```

- Acesse `http://localhost:8080/login` para criar uma conta e fazer login.
- Verifique a saúde dos containers: `docker compose ps`
- Pare e limpe os containers/volumes: `docker compose down -v`

### Opção B — Maven / IDE Local + PostgreSQL no Container

1. Suba apenas o container do PostgreSQL:
   ```powershell
   docker compose up -d db
   ```
2. Rode a aplicação com o Maven Wrapper (requer Java 25):
   ```powershell
   .\mvnw.cmd spring-boot:run
   ```

## Promovendo um Usuário para `ADMIN`

O banco inicia intencionalmente limpo, sem contas pré-cadastradas. Após cadastrar sua conta, promova-a via SQL:

**Localmente com Docker Compose:**
```powershell
docker compose exec db psql -U appuser -d appdb -c "UPDATE users SET role = 'ADMIN' WHERE email = 'user@example.com';"
```

**Em um banco PostgreSQL gerenciado na nuvem (Neon, Supabase, etc.):**
```sql
UPDATE users SET role = 'ADMIN' WHERE email = 'user@example.com';
```

> Como a `role` vai gravada dentro do token JWT, faça **Sign Out** e **Sign In** novamente após a promoção para receber um novo token com permissão `ADMIN`.

## Executando os Testes Automatizados

Os testes são divididos em três níveis seriais de verificação:

1. **Testes unitários e de slice rápidos (sem Docker):**
   ```powershell
   .\mvnw.cmd test
   ```
2. **Verificação completa (unitários/slice + integração no PostgreSQL 16 real via Testcontainers):**
   ```powershell
   .\mvnw.cmd verify
   ```
3. **Smoke test E2E no Docker Compose** (constrói a imagem, valida `/health`, auth, CRUD completo, `PUT`/`PATCH`, paginação, RBAC `403`, promoção `ADMIN` via `psql`, exclusão `204` e persistência no volume após reiniciar o container da aplicação):
   ```powershell
   powershell -ExecutionPolicy Bypass -File .\scripts\smoke-test.ps1
   ```

## Guia de Deploy Agnóstico de Nuvem

Este repositório pode ser implantado sem alterações em qualquer provedor com suporte a `Dockerfile` (**Render**, **Koyeb**, **Railway**, **Fly.io**, etc.) combinado com qualquer PostgreSQL gerenciado (**Neon**, **Supabase**, **Aiven**, etc.):

1. Crie um banco PostgreSQL gerenciado e copie host, porta, nome do banco, usuário e senha.
2. Crie um serviço web Docker apontando para a branch `main` deste repositório e o `Dockerfile` da raiz.
3. Cadastre as variáveis de ambiente:
    - `DB_URL=jdbc:postgresql://<HOST>:<PORTA>/<BANCO>?sslmode=require`
    - `DB_USER=<USUARIO>`
    - `DB_PASSWORD=<SENHA>`
    - `JWT_SECRET=<CHAVE_ALEATORIA_COM_32+_CARACTERES>`
      *(A maioria dos provedores injeta `PORT` automaticamente.)*
4. Configure o health check do provedor para `GET /health`.
5. Após o deploy, confirme que `/health` retorna `{"status":"UP"}`, crie sua conta em `/login` e, se desejar, promova-a a `ADMIN` pelo console SQL do banco.

## Estrutura do Projeto

```text
spring-product-api/
├── Dockerfile
├── compose.yaml
├── .env.example
├── .dockerignore
├── pom.xml
├── scripts/
│   └── smoke-test.ps1
└── src/
    ├── main/
    │   ├── java/com/joao1paulo/springproductapi/
    │   │   ├── config/          (SecurityConfig, JwtAuthFilter)
    │   │   ├── controller/      (HealthController, AuthController, ProductController, ViewController)
    │   │   ├── dto/             (auth/*, product/*, common/PageResponse)
    │   │   ├── exception/       (GlobalExceptionHandler, ErrorResponse, domain exceptions)
    │   │   ├── model/           (User, Role, Product)
    │   │   ├── repository/      (UserRepository, ProductRepository)
    │   │   └── service/         (AuthService, TokenService, ProductService)
    │   └── resources/
    │       ├── application.properties
    │       ├── db/migration/V1__init_schema.sql
    │       └── templates/       (login.html, index.html)
    └── test/
        └── java/com/joao1paulo/springproductapi/
            ├── support/         (AbstractIntegrationTest)
            ├── controller/      (HealthControllerTest, ViewControllerTest, AuthIT, ProductIT)
            ├── exception/       (GlobalExceptionHandlerTest)
            ├── service/         (TokenServiceTest, AuthServiceTest, ProductServiceTest)
            └── ApplicationIT.java
```