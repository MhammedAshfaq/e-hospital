# E-Hospital Management System

A comprehensive hospital management system built with **Spring Boot 4.0.3** and **Java 21**. This is the parent project that serves as the foundation for the E-Hospital ecosystem.

---

## Table of Contents

- [Overview](#overview)
- [Tech Stack](#tech-stack)
- [Project Structure](#project-structure)
- [Prerequisites](#prerequisites)
- [Getting Started](#getting-started)
- [Build & Run](#build--run)
- [Maven Wrapper](#maven-wrapper)
- [Configuration](#configuration)
- [Project Modules](#project-modules)
- [Contributing](#contributing)
- [License](#license)

---

## Overview

The **E-Hospital Management System** is designed to digitize and streamline hospital operations. This parent project (`com.ehospital:e-hospital`) provides shared configuration, dependency management, and build tooling for the entire system.

| Property       | Value                        |
|----------------|------------------------------|
| Group ID       | `com.ehospital`              |
| Artifact ID    | `e-hospital`                 |
| Version        | `0.0.1-SNAPSHOT`             |
| Packaging      | JAR                          |
| Base Package   | `com.ehospital.e_hospital`   |

---

## Tech Stack

| Technology     | Version  | Purpose                          |
|----------------|----------|----------------------------------|
| Java           | 21 (LTS) | Programming language             |
| Spring Boot    | 4.0.3    | Application framework            |
| Apache Maven   | 3.9.12   | Build & dependency management    |
| Maven Wrapper  | 3.3.4    | Portable Maven execution         |

### Dependencies

| Dependency                     | Scope    | Description                              |
|--------------------------------|----------|------------------------------------------|
| `spring-boot-starter`          | compile  | Core Spring Boot starter (auto-config, logging, YAML support) |
| `spring-boot-starter-test`     | test     | Testing support (JUnit 5, Mockito, AssertJ, Spring Test)      |

---

## Project Structure

```
e-hospital/
├── .gitattributes            # Git line-ending and diff settings
├── .gitignore                # Ignored files and directories
├── .mvn/
│   └── wrapper/
│       └── maven-wrapper.properties  # Maven Wrapper configuration
├── mvnw                      # Maven Wrapper script (Unix/macOS)
├── mvnw.cmd                  # Maven Wrapper script (Windows)
├── pom.xml                   # Parent POM — project build configuration
├── HELP.md                   # Spring Boot generated reference notes
└── README.md                 # This file
```

---

## Prerequisites

Before you begin, ensure you have the following installed:

- **Java 21** (or higher) — [Download from Adoptium](https://adoptium.net/) or [Oracle](https://www.oracle.com/java/technologies/downloads/)
- **Git** — [Download](https://git-scm.com/downloads)
- **Maven 3.9+** *(optional — the included Maven Wrapper handles this automatically)*

Verify your Java installation:

```bash
java -version
# Expected: openjdk version "21.x.x" or similar
```

---

## Getting Started

### 1. Clone the Repository

```bash
git clone <repository-url>
cd e-hospital
```

### 2. Build the Project

Using the Maven Wrapper (no local Maven installation required):

```bash
# Unix/macOS
./mvnw clean install

# Windows
mvnw.cmd clean install
```

Or with a locally installed Maven:

```bash
mvn clean install
```

---

## Build & Run

### Build

```bash
./mvnw clean package
```

### Run

```bash
./mvnw spring-boot:run
```

Or run the packaged JAR directly:

```bash
java -jar target/e-hospital-0.0.1-SNAPSHOT.jar
```

### Run Tests

```bash
./mvnw test
```

### Skip Tests During Build

```bash
./mvnw clean package -DskipTests
```

### Generate OCI / Docker Image

Spring Boot's built-in Buildpacks support allows you to create a container image without a Dockerfile:

```bash
./mvnw spring-boot:build-image
```

See the [Spring Boot OCI Image documentation](https://docs.spring.io/spring-boot/4.0.3/maven-plugin/build-image.html) for details.

---

## Maven Wrapper

This project includes the **Maven Wrapper** so you don't need Maven installed globally. The wrapper automatically downloads Maven `3.9.12` on first use.

| File                                  | Purpose                              |
|---------------------------------------|--------------------------------------|
| `mvnw`                               | Wrapper script for Unix/macOS        |
| `mvnw.cmd`                           | Wrapper script for Windows           |
| `.mvn/wrapper/maven-wrapper.properties` | Wrapper version and Maven distribution URL |

---

## Configuration

### Application Configuration

Application-specific properties can be configured by creating the following files in `src/main/resources/`:

| File                        | Purpose                                      |
|-----------------------------|----------------------------------------------|
| `application.properties`    | Default application configuration            |
| `application.yml`           | YAML-based configuration (alternative)       |
| `application-dev.properties`| Development profile configuration            |
| `application-prod.properties`| Production profile configuration            |

### POM Notes

- The `pom.xml` inherits from `spring-boot-starter-parent` (v4.0.3), which provides dependency management, plugin defaults, and sensible configuration.
- Empty `<license>` and `<developer>` overrides are included to prevent inheriting placeholder values from the Spring Boot parent POM. Remove these overrides if you switch to a custom parent and want inheritance.

---

## Project Modules

This parent project is designed to support a modular E-Hospital system. Future child modules may include:

| Module (Planned)         | Description                                           |
|--------------------------|-------------------------------------------------------|
| `e-hospital-gateway`     | API Gateway for routing and load balancing             |
| `e-hospital-auth`        | Authentication and authorization service               |
| `e-hospital-patient`     | Patient registration and records management            |
| `e-hospital-doctor`      | Doctor profiles and schedule management                |
| `e-hospital-appointment` | Appointment booking and management                     |
| `e-hospital-billing`     | Billing, invoicing, and payment processing              |
| `e-hospital-pharmacy`    | Pharmacy inventory and prescription management          |
| `e-hospital-lab`         | Laboratory test orders and results                      |
| `e-hospital-notification`| Email, SMS, and push notification service               |
| `e-hospital-common`      | Shared DTOs, utilities, and constants                   |

> **Note:** These are suggested modules. Actual implementation may vary based on requirements.

---

## Contributing

1. Fork the repository
2. Create a feature branch (`git checkout -b feature/your-feature`)
3. Commit your changes (`git commit -m "Add your feature"`)
4. Push to the branch (`git push origin feature/your-feature`)
5. Open a Pull Request

### Code Style

- Follow standard Java naming conventions
- Use meaningful variable and method names
- Write unit tests for new functionality
- Keep methods focused and concise

---

## License

This project is currently unlicensed. Add a license file (`LICENSE`) to define usage terms.

---

## Reference Documentation

- [Spring Boot 4.0.3 Documentation](https://docs.spring.io/spring-boot/4.0.3/)
- [Spring Boot Maven Plugin](https://docs.spring.io/spring-boot/4.0.3/maven-plugin)
- [Apache Maven Documentation](https://maven.apache.org/guides/index.html)
- [Java 21 Documentation](https://docs.oracle.com/en/java/javase/21/)

---

> **E-Hospital Management System** — Digitizing healthcare, one module at a time.
