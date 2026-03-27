# GIA POC - Backend de Generación de Contratos

API REST para gestión de plantillas de contratos y generación dinámica de PDFs usando JasperReports.

## Descripción

Este backend proporciona:

- **CRUD de plantillas** de contratos con variables dinámicas
- **Generación de PDFs** individuales con JasperReports
- **Generación masiva** de contratos (ZIP o PDF único)
- **Renderizado de tablas HTML** a elementos nativos Jasper
- **Encabezados personalizables** con logo y título

---

## Stack Tecnológico

| Tecnología | Versión | Propósito |
|------------|---------|-----------|
| **Java** | 17+ | Lenguaje principal |
| **Spring Boot** | 3.x | Framework backend |
| **JasperReports** | 6.x | Motor de generación de PDFs |
| **PostgreSQL/MySQL** | - | Base de datos |
| **Spring Data JPA** | - | ORM y persistencia |
| **Maven/Gradle** | - | Gestión de dependencias |

---

## Arquitectura

```
src/main/java/com/gia/poccontratos/
├── controller/
│   └── ContractTemplateController.java   # Endpoints REST
├── entity/
│   ├── ContractTemplate.java             # Plantilla principal
│   ├── TemplateVariable.java             # Variables {{key}}
│   ├── TemplateSignature.java            # Bloques de firma
│   └── TemplateHeader.java               # Encabezado del documento
├── repository/
│   └── ContractTemplateRepository.java   # Acceso a datos
├── services/
│   ├── ContractTemplateService.java      # Lógica de negocio
│   ├── PdfGeneratorService.java          # Orquestador de generación
│   ├── JrxmlBuilderService.java          # Construcción dinámica de JRXML
│   ├── TableParserService.java           # Parser HTML → Jasper nativo
│   └── BulkGeneratorService.java         # Generación masiva async
├── record/
│   └── HtmlSegment.java                  # Segmentos TEXT/TABLE
└── dto/
    ├── GenerateRequest.java              # Request de generación
    └── BulkGenerateRequest.java          # Request masivo
```

---

## Endpoints API

### Plantillas

| Método | Endpoint | Descripción |
|--------|----------|-------------|
| `GET` | `/api/contract-templates` | Listar todas las plantillas |
| `GET` | `/api/contract-templates/{id}` | Obtener plantilla por ID |
| `POST` | `/api/contract-templates` | Crear nueva plantilla |
| `PUT` | `/api/contract-templates/{id}` | Actualizar plantilla |
| `DELETE` | `/api/contract-templates/{id}` | Eliminar plantilla |

### Generación de PDFs

| Método | Endpoint | Descripción |
|--------|----------|-------------|
| `POST` | `/api/contract-templates/generate` | Generar PDF individual |
| `POST` | `/api/contract-templates/generate/bulk` | Iniciar generación masiva |
| `GET` | `/api/contract-templates/generate/bulk/{jobId}/status` | Estado del job |
| `GET` | `/api/contract-templates/generate/bulk/{jobId}/download/zip` | Descargar ZIP |
| `GET` | `/api/contract-templates/generate/bulk/{jobId}/download/pdf` | Descargar PDF único |

---

## Modelos de Datos

### ContractTemplate

```java
@Entity
public class ContractTemplate {
    @Id @GeneratedValue
    private Long id;
    
    private String name;
    private String description;
    
    @Lob
    private String htmlContent;      // HTML con {{variables}}
    
    private Integer version;
    
    @OneToMany(cascade = ALL)
    private List<TemplateVariable> variables;
    
    @OneToMany(cascade = ALL)
    private List<TemplateSignature> signatures;
    
    @Embedded
    private TemplateHeader header;
}
```

### TemplateVariable

```java
@Entity
public class TemplateVariable {
    @Id @GeneratedValue
    private Long id;
    
    private String varKey;        // nombre_contratista
    private String label;         // "Nombre del Contratista"
    private String varType;       // text, date, currency, number, id
    private boolean required;
    private int displayOrder;
    private String fakeValue;     // Valor de prueba
}
```

### TemplateSignature

```java
@Entity
public class TemplateSignature {
    @Id @GeneratedValue
    private Long id;
    
    private String roleLabel;         // "EL CONTRATANTE"
    private String nameVariable;      // "{{nombre_contratante}}"
    private String idVariable;        // "{{cedula_contratante}}"
    private String positionVariable;  // "{{cargo_contratante}}"
    private int displayOrder;
}
```

### TemplateHeader

```java
@Embeddable
public class TemplateHeader {
    private String title;
    private String logoUrl;       // Base64 o URL
    private Integer logoWidth;
    private Integer logoHeight;
    private String logoPosition;  // left, center, right
    private Boolean showDivider;
}
```

---

## Servicios Principales

### JrxmlBuilderService

Genera el XML de JasperReports dinámicamente según la plantilla:

```java
@Service
public class JrxmlBuilderService {
    
    public String build(ContractTemplate template) {
        // 1. Generar parámetros Jasper desde variables
        // 2. Construir pageHeader con logo y título
        // 3. Detectar tablas en HTML y elegir flujo:
        //    - Sin tablas: un textField HTML con stretch
        //    - Con tablas: frames mixtos (texto + tabla nativa)
        // 4. Generar bloque de firmas
        // 5. Agregar footer con número de página
    }
}
```

### TableParserService

Extrae y parsea tablas HTML:

```java
@Service
public class TableParserService {
    
    // Divide HTML en segmentos preservando orden
    public List<HtmlSegment> extractSegments(String html);
    
    // Parsea <table> a lista de filas/celdas
    public List<List<String>> parseTable(String tableHtml);
    
    // Detecta si primera fila tiene <th>
    public boolean hasHeader(String tableHtml);
}
```

### HtmlSegment Record

```java
public record HtmlSegment(Type type, String content) {
    public enum Type { TEXT, TABLE }
}
```

---

## Flujo de Generación de PDF

```
┌─────────────────────────────────────────────────────────────────┐
│  Request: { templateId: 1, data: { nombre: "Juan", ... } }      │
└─────────────────────────────────────────────────────────────────┘
                              │
                              ▼
┌─────────────────────────────────────────────────────────────────┐
│  1. Cargar plantilla desde BD                                    │
│  2. JrxmlBuilderService.build(template) → JRXML string          │
│  3. JasperCompileManager.compile(jrxml) → JasperReport          │
│  4. Crear Map<String, Object> con parámetros del request        │
│  5. JasperFillManager.fill(report, params) → JasperPrint        │
│  6. JasperExportManager.exportToPdf() → byte[]                  │
└─────────────────────────────────────────────────────────────────┘
                              │
                              ▼
┌─────────────────────────────────────────────────────────────────┐
│  Response: application/pdf (blob)                                │
└─────────────────────────────────────────────────────────────────┘
```

---

## Generación Masiva (Bulk)

```java
@Service
public class BulkGeneratorService {
    
    @Async
    public void processBulk(String jobId, Long templateId, 
                            String outputMode, 
                            List<Map<String, String>> contracts) {
        // 1. Crear job en estado PENDING
        // 2. Por cada contrato:
        //    - Generar PDF individual
        //    - Actualizar progreso
        // 3. Según outputMode:
        //    - ZIP: empaquetar PDFs individuales
        //    - SINGLE_PDF: concatenar todos en uno
        //    - BOTH: generar ambos
        // 4. Marcar job como DONE
    }
}
```

### Estados del Job

| Estado | Descripción |
|--------|-------------|
| `PENDING` | En cola, esperando procesamiento |
| `PROCESSING` | Generando contratos |
| `DONE` | Completado exitosamente |
| `ERROR` | Error durante la generación |

---

## Configuración

### application.properties

```properties
# Base de datos
spring.datasource.url=jdbc:postgresql://localhost:5432/gia_contratos
spring.datasource.username=postgres
spring.datasource.password=secret

# JPA
spring.jpa.hibernate.ddl-auto=update
spring.jpa.show-sql=false

# Servidor
server.port=8082

# CORS
cors.allowed-origins=http://localhost:4200

# Tamaño máximo de request (para logos grandes)
spring.servlet.multipart.max-file-size=10MB
spring.servlet.multipart.max-request-size=10MB

# Async para bulk
spring.task.execution.pool.core-size=4
spring.task.execution.pool.max-size=8
```

### CORS Configuration

```java
@Configuration
public class CorsConfig implements WebMvcConfigurer {
    
    @Override
    public void addCorsMappings(CorsRegistry registry) {
        registry.addMapping("/api/**")
            .allowedOrigins("http://localhost:4200")
            .allowedMethods("GET", "POST", "PUT", "DELETE")
            .allowedHeaders("*");
    }
}
```

---

## Dependencias Maven

```xml
<dependencies>
    <!-- Spring Boot -->
    <dependency>
        <groupId>org.springframework.boot</groupId>
        <artifactId>spring-boot-starter-web</artifactId>
    </dependency>
    <dependency>
        <groupId>org.springframework.boot</groupId>
        <artifactId>spring-boot-starter-data-jpa</artifactId>
    </dependency>
    
    <!-- JasperReports -->
    <dependency>
        <groupId>net.sf.jasperreports</groupId>
        <artifactId>jasperreports</artifactId>
        <version>6.20.0</version>
    </dependency>
    
    <!-- Base de datos -->
    <dependency>
        <groupId>org.postgresql</groupId>
        <artifactId>postgresql</artifactId>
        <scope>runtime</scope>
    </dependency>
    
    <!-- Utilidades -->
    <dependency>
        <groupId>org.projectlombok</groupId>
        <artifactId>lombok</artifactId>
        <optional>true</optional>
    </dependency>
</dependencies>
```

---

## Ejecución

### Requisitos
- Java 17+
- Maven 3.8+ o Gradle 8+
- PostgreSQL 14+ (o MySQL 8+)

### Desarrollo

```bash
# Con Maven
mvn spring-boot:run

# Con Gradle
./gradlew bootRun
```

### Build de Producción

```bash
# Maven
mvn clean package -DskipTests
java -jar target/poc-contratos-0.0.1-SNAPSHOT.jar

# Gradle
./gradlew bootJar
java -jar build/libs/poc-contratos-0.0.1-SNAPSHOT.jar
```

---

## Ejemplo de Request

### Generar PDF Individual

```bash
curl -X POST http://localhost:8082/api/contract-templates/generate \
  -H "Content-Type: application/json" \
  -d '{
    "templateId": 1,
    "data": {
      "nombre_contratante": "María García",
      "cedula_contratante": "52.123.456",
      "cargo_contratante": "Gerente General",
      "nombre_contratista": "Carlos López",
      "cedula_contratista": "1.098.765.432"
    }
  }' \
  --output contrato.pdf
```

### Generación Masiva

```bash
curl -X POST http://localhost:8082/api/contract-templates/generate/bulk \
  -H "Content-Type: application/json" \
  -d '{
    "templateId": 1,
    "outputMode": "BOTH",
    "contracts": [
      { "nombre_contratante": "María", ... },
      { "nombre_contratante": "Pedro", ... }
    ]
  }'
# Response: { "jobId": "abc-123", "status": "PENDING" }
```

---

## Notas Técnicas

### Manejo de Tablas HTML

El sistema detecta `<table>` en el HTML y las convierte a elementos nativos de Jasper:
- Cada tabla se renderiza como un `<frame>` con rectangles y staticText
- El texto antes/después de la tabla se renderiza como textFields HTML
- Se preserva el orden original del contenido

### Flujo de Frames en JRXML

```xml
<!-- Texto antes de tabla -->
<frame>
    <reportElement positionType="Float"/>
    <textField isStretchWithOverflow="true" markup="html">
        ...
    </textField>
</frame>

<!-- Tabla nativa -->
<frame>
    <reportElement positionType="Float"/>
    <rectangle><!-- Fila header --></rectangle>
    <staticText><!-- Celda --></staticText>
    ...
</frame>

<!-- Texto después de tabla -->
<frame>
    <reportElement positionType="Float" .../>
    <textField isStretchWithOverflow="true" markup="html">
        ...
    </textField>
</frame>
```

---

## Licencia

Proyecto privado - Grupo ASD © 2026
****