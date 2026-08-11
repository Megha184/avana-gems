# Per-environment configuration

The API sources its Razorpay key id, key secret, and webhook secret from
environment variables, with distinct values per environment
(Requirement 10.2). The Spring profile selects the matching config layer:

| Environment | Profile (`SPRING_PROFILES_ACTIVE`) | Config file                | Razorpay keys                       |
| ----------- | ---------------------------------- | -------------------------- | ----------------------------------- |
| Development | `dev`                              | `application-dev.yml`      | test keys (`rzp_test_*`)            |
| QA          | `qa`                               | `application-qa.yml`       | test keys (`rzp_test_*`)            |
| Production  | `prod`                             | `application-prod.yml`     | live keys after first live payment  |

Each `*.env.example` here is a committed template with placeholders only.
Copy it to an untracked file (`dev.env`, `qa.env`, `prod.env` — all matched by
the repo's `.gitignore`) and fill in that environment's real values. Load it
into the service, e.g. with systemd:

```ini
[Service]
EnvironmentFile=/etc/avna-gems/prod.env
```

or for a local shell:

```bash
set -a; source deploy/env/dev.env; set +a
cd backend && ./mvnw spring-boot:run
```

## Fail-fast guarantee (Requirement 10.6)

`RazorpayProperties` (task 6.1) validates the three Razorpay values at startup.
If any is missing or blank the application aborts before serving any request,
with a validation error naming the missing property, e.g.:

```
Binding to target ... failed:
    Property: avna.payment.webhook-secret
    Reason: avna.payment.webhook-secret must not be blank
```

The `qa` and `prod` profiles additionally declare the database variables
without fallbacks, so a missing `AVNA_DB_URL`/`AVNA_DB_USER`/`AVNA_DB_PASSWORD`
also aborts startup naming the unresolved variable.
