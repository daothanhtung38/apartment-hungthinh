import org.hibernate.boot.MetadataSources;
import org.hibernate.boot.registry.StandardServiceRegistryBuilder;
import jakarta.persistence.Entity;
import java.nio.file.*;

/** Maintainer tool. Writes DDL only, never connects to or changes a database. */
public class ExportSchema {
    public static void main(String[] args) throws Exception {
        Path root=Path.of("target/classes"), output=Path.of("target/generated-schema.sql");
        Files.deleteIfExists(output);
        var registry=new StandardServiceRegistryBuilder()
            .applySetting("hibernate.dialect","org.hibernate.dialect.PostgreSQLDialect")
            .applySetting("hibernate.boot.allow_jdbc_metadata_access",false)
            .applySetting("hibernate.physical_naming_strategy","org.hibernate.boot.model.naming.PhysicalNamingStrategySnakeCaseImpl")
            .applySetting("jakarta.persistence.schema-generation.database.action","none")
            .applySetting("jakarta.persistence.schema-generation.scripts.action","create")
            .applySetting("jakarta.persistence.schema-generation.scripts.create-target",output.toAbsolutePath().toString())
            .build();
        try {
            var sources=new MetadataSources(registry);
            try(var files=Files.walk(root.resolve("com/hungthinh/hungthinh"))){
                for(Path file:files.filter(f->f.toString().endsWith(".class")).sorted().toList()){
                    String name=root.relativize(file).toString().replace('\\','.').replace('/','.').replaceAll("\\.class$","");
                    Class<?> type=Class.forName(name,false,ExportSchema.class.getClassLoader());
                    if(type.isAnnotationPresent(Entity.class))sources.addAnnotatedClass(type);
                }
            }
            sources.buildMetadata().buildSessionFactory().close();
        } finally {StandardServiceRegistryBuilder.destroy(registry);}
    }
}
