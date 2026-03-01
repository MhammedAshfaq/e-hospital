# E-Hospital Config Repository

Centralized configuration repository for the E-Hospital microservices using Spring Cloud Config.

## Services Covered

- `service-registry`
- `api-gateway`
- `auth-service`
- `user-service`
- `notification-service`

## File Naming Convention

Spring Cloud Config resolves files by:

- `{application}.yml` for default profile
- `{application}-{profile}.yml` for specific profile
- `application.yml` and `application-{profile}.yml` for shared/global config

Examples:

- `api-gateway.yml`
- `api-gateway-docker.yml`
- `api-gateway-dev.yml`

## Profiles in This Repo

- **Default / Local**: base files like `auth-service.yml`
- **Docker**: `*-docker.yml` overrides for container networking (`postgres`, `rabbitmq`, `service-registry`, `jaeger`)
- **Dev**: `*-dev.yml` files are safe no-op override files by default; add only real overrides

## Current Config Layout

- `application.yml`
- `application-docker.yml`
- `application-dev.yml`
- `service-registry.yml`
- `service-registry-docker.yml`
- `service-registry-dev.yml`
- `api-gateway.yml`
- `api-gateway-docker.yml`
- `api-gateway-dev.yml`
- `auth-service.yml`
- `auth-service-docker.yml`
- `auth-service-dev.yml`
- `user-service.yml`
- `user-service-docker.yml`
- `user-service-dev.yml`
- `notification-service.yml`
- `notification-service-docker.yml`
- `notification-service-dev.yml`

## Usage from Services

In each microservice, set:

- `spring.application.name` to the service name (for example `user-service`)
- active profile as needed:
  - local/default: no profile (or `default`)
  - docker: `SPRING_PROFILES_ACTIVE=docker`
  - dev: `SPRING_PROFILES_ACTIVE=dev`

Then the Config Server resolves:

- `/{application}/{profile}`

Examples:

- `/user-service/default`
- `/user-service/docker`
- `/user-service/dev`

## Security Notes

- Do not commit real secrets in this repository.
- Use environment variables, secret managers, or encrypted values for sensitive properties (`JWT_SECRET`, DB passwords, mail credentials, etc.).

## Validation Notes

- Keep only one config repo copy. You currently have two folders named `e-hospital-config-repo` (one inside this project and one at `/Users/apple/Desktop/Java/e-hospital-config-repo`). Use one source of truth before pushing to Git.
- Avoid empty YAML keys in profile files (for example `port:` without value), because they override base values with `null` and can break startup.
