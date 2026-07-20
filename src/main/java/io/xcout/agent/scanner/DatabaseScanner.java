package io.xcout.agent.scanner;

import io.xcout.agent.model.ServiceMetadata.DatabaseInfo;
import jakarta.persistence.EntityManagerFactory;
import jakarta.persistence.Table;
import jakarta.persistence.metamodel.EntityType;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

/**
 * Reads JPA entity metadata to find all database tables this service owns.
 * Uses the JPA metamodel — no reflection tricks needed.
 */
public class DatabaseScanner {

    private static final Logger log = LoggerFactory.getLogger(DatabaseScanner.class);
    private static final Pattern CAMEL_TO_SNAKE = Pattern.compile("([a-z])([A-Z])");

    private final EntityManagerFactory emf;

    public DatabaseScanner(EntityManagerFactory emf) {
        this.emf = emf;
    }

    public List<DatabaseInfo> scan() {
        List<DatabaseInfo> tables = new ArrayList<>();

        for (EntityType<?> entity : emf.getMetamodel().getEntities()) {
            Class<?> javaType = entity.getJavaType();
            String entityClass = javaType.getSimpleName();
            String tableName = resolveTableName(javaType);
            tables.add(new DatabaseInfo(tableName, entityClass));
        }

        log.info("[xcout-agent] Scanned {} database tables", tables.size());
        return tables;
    }

    public static class NoOp extends DatabaseScanner {
        public NoOp() { super(null); }
        @Override public List<DatabaseInfo> scan() { return List.of(); }
    }

    private String resolveTableName(Class<?> javaType) {
        Table tableAnnotation = javaType.getAnnotation(Table.class);
        if (tableAnnotation != null && !tableAnnotation.name().isBlank()) {
            return tableAnnotation.name();
        }
        // JPA default: CamelCase → snake_case
        return CAMEL_TO_SNAKE.matcher(javaType.getSimpleName())
                .replaceAll("$1_$2")
                .toLowerCase();
    }
}
