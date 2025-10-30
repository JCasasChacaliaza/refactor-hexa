# Getting Started

### Reference Documentation

For further reference, please consider the following sections:

* [Official Apache Maven documentation](https://maven.apache.org/guides/index.html)
* [Spring Boot Maven Plugin Reference Guide](https://docs.spring.io/spring-boot/3.5.7/maven-plugin)
* [Create an OCI image](https://docs.spring.io/spring-boot/3.5.7/maven-plugin/build-image.html)
* [Spring Web](https://docs.spring.io/spring-boot/3.5.7/reference/web/servlet.html)

### Guides

The following guides illustrate how to use some features concretely:

* [Building a RESTful Web Service](https://spring.io/guides/gs/rest-service/)
* [Serving Web Content with Spring MVC](https://spring.io/guides/gs/serving-web-content/)
* [Building REST services with Spring](https://spring.io/guides/tutorials/rest/)

### Maven Parent overrides

Due to Maven's design, elements are inherited from the parent POM to the project POM.
While most of the inheritance is fine, it also inherits unwanted elements like `<license>` and `<developers>` from the
parent.
To prevent this, the project POM contains empty overrides for these elements.
If you manually switch to a different parent and actually want the inheritance, you need to remove those overrides.

Herramienta CLI para **reorganizar** automáticamente un microservicio Java 17 + Spring Boot a **Arquitectura Hexagonal**, **sin cambiar la lógica**, solo moviendo paquetes/clases y actualizando `package`/`import`.


- **Entrada**: raíz del proyecto (Gradle o Maven).
- **Salida**: estructura estándar hexagonal:
- `com.acme.ms.domain` (modelo, agregados, value objects, puertos)
- `com.acme.ms.application` (casos de uso / services de aplicación)
- `com.acme.ms.infrastructure` (configs, seguridad, mapeos, integraciones, repos impl, mappers, DTO externos)
- `com.acme.ms.adapters.in` (REST, GraphQL, Messaging consumers)
- `com.acme.ms.adapters.out` (Feign, repositorios JPA/Reactive **impl**, colas, SFTP)


Opcionalmente usa una **API de IA** (modelo LLM) para mejorar la clasificación de paquetes.