# LaDoctaParking

LaDoctaParking es un sistema de gestión de estacionamiento inteligente desarrollado como proyecto de tesis. La aplicación fue diseñada bajo una arquitectura basada en microservicios y tiene como objetivo optimizar la administración de estacionamientos, reservas y pagos mediante una plataforma moderna, escalable y desacoplada.

El proyecto integra frontend en Angular, backend con Spring Boot, autenticación JWT, Docker, API Gateway y múltiples bases de datos MySQL.

---

# Descripción del proyecto

LaDoctaParking permite a los usuarios:

* Registrarse e iniciar sesión de forma segura
* Reservar espacios de estacionamiento
* Consultar disponibilidad en tiempo real
* Gestionar pagos
* Visualizar información del estacionamiento
* Administrar reservas y usuarios

Además, el sistema cuenta con un panel administrativo para la gestión completa de la plataforma.

El objetivo principal del proyecto fue aplicar conceptos de:

* Arquitectura de microservicios
* APIs REST
* Seguridad y autenticación
* Contenedorización con Docker
* Comunicación entre servicios
* Desarrollo full stack
* Persistencia de datos
* Escalabilidad y separación de responsabilidades

---

# Arquitectura

La aplicación fue desarrollada utilizando una arquitectura basada en microservicios.

## Componentes principales

```bash
Frontend Angular
        │
        ▼
API Gateway
        │
 ┌───────────────┬───────────────┐
 ▼               ▼               
User Service     Core Service
 │               │
 ▼               ▼
MySQL Users      MySQL Core
```

## Microservicios

### Gateway Service

Servicio encargado de centralizar el acceso a los microservicios.

Responsabilidades:

* Enrutamiento de requests
* Validación JWT
* Seguridad
* Gestión de acceso a endpoints
* Punto único de entrada al sistema

Tecnologías utilizadas:

* Spring Cloud Gateway
* Spring WebFlux
* JWT
* Spring Boot Actuator

Puerto:

```bash
8080
```

---

### User Service

Microservicio encargado de la gestión de usuarios y autenticación.

Responsabilidades:

* Registro de usuarios
* Login
* Autenticación JWT
* Gestión de perfiles
* Seguridad
* Envío de mails

Tecnologías utilizadas:

* Spring Boot
* Spring Security
* JPA / Hibernate
* MySQL
* JWT
* Swagger/OpenAPI
* Spring Validation

Puerto:

```bash
8081
```

---

### Core Service

Microservicio principal encargado de la lógica de negocio del sistema.

Responsabilidades:

* Gestión de estacionamientos
* Gestión de reservas
* Gestión de pagos
* Generación de QR
* Administración general
* Disponibilidad de espacios

Tecnologías utilizadas:

* Spring Boot
* Spring Security
* JPA / Hibernate
* MySQL
* Mercado Pago SDK
* ZXing QR Generator
* Swagger/OpenAPI
* ModelMapper

Puerto:

```bash
8082
```

---

# Frontend

El frontend fue desarrollado con Angular y Angular Material.

Características:

* Arquitectura modular
* Componentes reutilizables
* Formularios reactivos
* Interfaz responsive
* Dashboard administrativo
* Visualización dinámica de información
* Integración con APIs REST
* Gráficos y estadísticas

Tecnologías utilizadas:

* Angular 20
* Angular Material
* TypeScript
* RxJS
* Chart.js
* ng2-charts
* TailwindCSS
* HTML5
* CSS3

---

# Base de datos

El sistema utiliza dos bases de datos MySQL separadas:

## users_db

Encargada de:

* Usuarios
* Roles
* Seguridad
* Autenticación

## core_db

Encargada de:

* Reservas
* Estacionamientos
* Pagos
* Información operativa

Esta separación permite una arquitectura más desacoplada y organizada.

---

# Docker y contenedorización

La aplicación fue dockerizada utilizando Docker y Docker Compose.

Servicios configurados:

* mysql_users
* mysql_core
* user-service
* core-service
* gateway-service

Características:

* Red privada entre servicios
* Persistencia mediante volúmenes
* Healthchecks
* Inicialización automática de bases de datos
* Despliegue simplificado

---

# Seguridad

El sistema implementa autenticación y autorización utilizando JWT.

Características de seguridad:

* Spring Security
* JWT Authentication
* Protección de endpoints
* Roles y permisos
* Validación de tokens desde Gateway
* Arquitectura desacoplada de autenticación

---

# Funcionalidades principales

## Usuarios

* Registro e inicio de sesión
* Gestión de perfil
* Autenticación segura
* Recuperación y validación de acceso

## Estacionamiento

* Visualización de espacios
* Gestión de disponibilidad
* Control de reservas
* Administración de plazas

## Reservas

* Creación de reservas
* Gestión de horarios
* Confirmaciones
* Control de disponibilidad

## Pagos

* Integración con Mercado Pago
* Gestión de transacciones
* Confirmación de pagos

## Administración

* Dashboard administrativo
* Gestión de usuarios
* Gestión de estacionamientos
* Gestión de reservas
* Visualización general del sistema

---

# Tecnologías utilizadas

## Frontend

* Angular 20
* Angular Material
* TypeScript
* TailwindCSS
* RxJS
* Chart.js

## Backend

* Java 17
* Spring Boot 3
* Spring Security
* Spring Cloud Gateway
* Spring WebFlux
* Spring Validation
* JPA / Hibernate
* Swagger/OpenAPI
* JWT

## Base de datos

* MySQL 8

## DevOps y herramientas

* Docker
* Docker Compose
* Maven
* Git
* GitHub
* Postman

## Integraciones

* Mercado Pago SDK
* ZXing QR Generator
* Java Mail Sender

---

# Instalación y ejecución

## Clonar repositorio

```bash
git clone https://github.com/sofi665/ladocta-parking.git
```

---

# Ejecución con Docker

Desde la raíz del proyecto:

```bash
docker-compose up --build
```

Servicios disponibles:

```bash
Gateway:       http://localhost:8080
User Service:  http://localhost:8081
Core Service:  http://localhost:8082
```

Bases de datos:

```bash
MySQL Users: localhost:3307
MySQL Core:  localhost:3308
```

---

# Estructura del proyecto

```bash
ladocta-parking/
│
├── frontend/
│   ├── src/
│   ├── public/
│   └── angular.json
│
├── gateway/
│   └── gateway/
│
├── user-service/
│   └── user-service/
│
├── core-service/
│   └── src/
│
├── mysql/
│   ├── init/
│   └── coreinit/
│
└── docker-compose.yml
```

---

# APIs y documentación

Los microservicios cuentan con documentación Swagger/OpenAPI.

Tecnologías utilizadas:

* springdoc-openapi
* Swagger UI

---

# Objetivos del proyecto

* Aplicar arquitectura de microservicios
* Implementar autenticación segura
* Desarrollar una solución full stack escalable
* Integrar múltiples tecnologías modernas
* Implementar comunicación entre servicios
* Utilizar contenedores Docker
* Resolver una problemática real de gestión de estacionamiento

---

# Aprendizajes obtenidos

Durante el desarrollo del proyecto se trabajó en:

* Arquitectura de microservicios
* Desarrollo full stack
* APIs REST
* Seguridad con JWT
* Docker y contenedorización
* Comunicación entre servicios
* Diseño de arquitectura distribuida
* Angular y frontend moderno
* Persistencia con MySQL
* Integración de servicios externos
* Organización de proyectos grandes
* Git y control de versiones

---

# Capturas recomendadas para el repositorio

Se recomienda incluir:

* Pantalla principal
* Login y registro
* Dashboard administrativo
* Visualización de estacionamientos
* Gestión de reservas
* Integración de pagos
* Arquitectura del sistema
* Docker y servicios activos

---

# Posibles mejoras futuras

* Despliegue cloud
* Kubernetes
* Notificaciones en tiempo real
* Aplicación mobile
* Métricas y monitoreo
* Sistema de reportes avanzados
* Escalado horizontal
* Observabilidad y logging centralizado

---

# Autores

Sofía Dorado Arias

Desarrolladora Full Stack Junior.

Linkedin: www.linkedin.com/in/sofia-dorado-arias

GitHub: https://github.com/sofi665
  
Nahuel Ubal
