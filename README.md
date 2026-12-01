# service-desk-fullstack

[Português](#português) | [English](#english)

---

## Português

Sistema completo de **Service Desk (Central de Chamados)** full-stack com **Spring Boot 3.5 (Java 21)**, **Angular 19**, **autenticação JWT com RBAC (`CUSTOMER`, `AGENT`, `ADMIN`)**, **fila priorizada**, **atribuição concorrente segura**, **prazos de SLA automáticos**, **comentários públicos e notas internas**, **histórico de auditoria** e **painel operacional**, com **PostgreSQL + Flyway** e **Docker Compose**.

### Arquitetura

- **`backend/` (Spring Boot 3.5 + JPA + Flyway + Spring Security + JJWT):**
  - **Perfis e RBAC:**
    - `CUSTOMER`: abre chamados, acompanha apenas os próprios chamados, vê apenas comentários públicos e pode fechar (`CLOSED`) chamados próprios já `RESOLVED`.
    - `AGENT`: acessa a fila (`/api/tickets/queue`), assume chamados (`POST /api/tickets/{id}/claim` com lock pessimista `PESSIMISTIC_WRITE`), posta notas internas, muda status e visualiza o painel (`/api/dashboard/summary`).
    - `ADMIN`: todas as permissões de `AGENT` + criação de usuários (`POST /api/users`) e atribuição direta a qualquer agente (`PATCH /api/tickets/{id}/assign`).
  - **SLA automático por prioridade:** `URGENT` (2h), `HIGH` (8h), `MEDIUM` (24h), `LOW` (72h), com status calculado (`ON_TRACK`, `AT_RISK`, `BREACHED`, `MET`).
  - **Auditoria imutável:** tabela `ticket_audit_logs` registra criação, atribuição/claim, mudança de status e comentários/notas internas com ator, papel e timestamp.
- **`frontend/` (Angular 19 standalone + Signals + HttpInterceptor JWT + Nginx):**
  - Telas: Login/Cadastro (`/login`), Painel Operacional (`/dashboard`), Lista e Fila de Chamados (`/tickets`), Detalhe com Conversa, Atribuição e Histórico de Auditoria (`/tickets/:id`).
  - Proxy `/api` configurado tanto no dev server (`proxy.conf.json`) quanto no container Nginx (`nginx.conf`).

### Como rodar os testes (PowerShell 5.1)

**Backend (sem Docker — H2 em modo PostgreSQL + Flyway):**
```powershell
Set-Location backend
.\mvnw.cmd -B clean verify
```

**Frontend (testes unitários Vitest + build de produção Angular):**
```powershell
Set-Location frontend
npm ci
npm test
npm run build
```

### Como rodar o backend localmente com H2 ou PostgreSQL (PowerShell 5.1)

Gere uma chave `JWT_SECRET` segura (32 bytes aleatórios em Base64):
```powershell
$bytes = New-Object byte[] 32
[System.Security.Cryptography.RandomNumberGenerator]::Create().GetBytes($bytes)
$env:JWT_SECRET = [Convert]::ToBase64String($bytes)
```

### Como subir tudo com Docker Compose (PowerShell 5.1)

1. Copie `.env.example` para `.env`, substitua `JWT_SECRET` (gerado acima) e as senhas de bootstrap (`BOOTSTRAP_ADMIN_PASSWORD`, `BOOTSTRAP_AGENT_PASSWORD`):
```powershell
Copy-Item .env.example .env
```

2. Suba PostgreSQL, backend e frontend:
```powershell
docker compose up -d --build
```

3. Acesse o frontend em `http://localhost:4280` (no Docker Compose, o backend **não** publica porta diretamente no host — todo tráfego passa pelo Nginx) ou teste a saúde da API via proxy:
```powershell
Invoke-RestMethod -Uri http://localhost:4280/actuator/health
```

> **Proxy reverso e limite de login (`X-Forwarded-For`):** o Tomcat ativa `RemoteIpValve` (`server.forward-headers-strategy: native`) confiando **somente** no IP fixo do container Nginx (`172.29.42.10` via `TRUSTED_PROXY_REGEX`), e o `nginx.conf` sobrescreve `X-Forwarded-For` com `$remote_addr`. Assim, clientes distintos atrás do Nginx não se bloqueiam mutuamente no limite de 5 tentativas por `(IP + e-mail)` e origens externas não conseguem forjar `X-Forwarded-For`.

4. Para derrubar apenas este projeto:
```powershell
docker compose down -v
```

### Limitações declaradas

- **SLA em horas corridas (24×7):** o cálculo de SLA não desconta fins de semana, feriados ou horário comercial.
- **Armazenamento do JWT no frontend:** o token é guardado em `localStorage` para simplicidade de demonstração (o interceptor limpa a sessão e redireciona para `/login` ao receber `401`); em produção recomenda-se cookie `HttpOnly` + `SameSite` com refresh token e revogação.
- **Limite de tentativas de login em memória:** `LoginAttemptService` bloqueia após 5 falhas em 5 minutos por `(IP + e-mail)` retornando `429 Too Many Requests`; para múltiplas instâncias seria necessário armazenamento compartilhado (ex.: Redis).
- **Auditoria `npm audit --omit=dev` (Angular 19):** reporta 7 vulnerabilidades (3 moderadas, 4 altas) na linha `@angular/* <= 19.2.25` cuja correção exige salto major breaking change para Angular 21 (`npm audit fix --force`); mantido em Angular 19 para estabilidade do build.
- **Testes do backend usam H2 em modo PostgreSQL:** o mesmo schema Flyway roda no PostgreSQL 16 via `docker-compose.yml` (não usa Testcontainers).
- **Testes do frontend (Vitest):** cobrem helpers de domínio, paginação (`TicketsComponent`), autenticação (`AuthService`) e regras de permissão; não há suíte E2E de navegador acoplada ao repositório.

---

## English

Full-stack **Service Desk** application built with **Spring Boot 3.5 (Java 21)** and **Angular 19**, featuring **JWT authentication & RBAC (`CUSTOMER`, `AGENT`, `ADMIN`)**, **prioritized ticket queue**, **concurrency-safe claiming/assignment**, **automatic SLA tracking**, **public replies & internal notes**, **audit log history**, **operations dashboard**, **PostgreSQL + Flyway**, and **Docker Compose**.

### Running tests (PowerShell 5.1)

Backend (no Docker required):
```powershell
Set-Location backend
.\mvnw.cmd -B clean verify
```

Frontend (Vitest unit tests + Angular production build):
```powershell
Set-Location frontend
npm ci
npm test
npm run build
```

### Running with Docker Compose (PowerShell 5.1)

Generate a random 32-byte Base64 `JWT_SECRET`, copy `.env.example` to `.env`, set `JWT_SECRET` and bootstrap passwords, then run:
```powershell
docker compose up -d --build
```

3. Access the frontend at `http://localhost:4280` (in Docker Compose the backend is not published directly on the host — all traffic goes through Nginx, and Tomcat's `RemoteIpValve` trusts only the fixed Nginx container IP `172.29.42.10` via `TRUSTED_PROXY_REGEX` while Nginx sets `X-Forwarded-For $remote_addr` to prevent spoofing). Health check: `http://localhost:4280/actuator/health`.

Stop and remove only this stack:
```powershell
docker compose down -v
```

### Declared limitations

- **24×7 elapsed-time SLA:** business hours and holidays are not excluded.
- **JWT stored in `localStorage`:** chosen for local demo simplicity; production deployments should use `HttpOnly` cookies with refresh/revocation.
- **Backend tests use H2 in PostgreSQL mode** (no Testcontainers); real PostgreSQL 16 is configured in `docker-compose.yml`.
- **Frontend tests validate UI domain helpers via Vitest**; browser E2E tests are not bundled.

## License

MIT — Copyright (c) 2026 EaRHickenbick. See [LICENSE](LICENSE).
