# ITP Banking Config Repo

Put these files in a separate GitHub repository and point `GH_URI` to it from the config server.

Suggested files:
- `application.yml` for shared defaults
- `account.yml`
- `account-query.yml`
- `customer.yml`
- `pipeline.yml`
- `gateway-server.yml`
- `front-bff.yml`
- `admin-bff.yml`
- `iam-service.yml`

The config server will load them by `spring.application.name`.

