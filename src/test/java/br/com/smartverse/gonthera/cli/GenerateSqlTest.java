package br.com.smartverse.gonthera.cli;

import br.com.smartverse.gonthera.cli.enuns.Language;
import br.com.smartverse.gonthera.cli.model.Properties;
import br.com.smartverse.gonthera.cli.service.common.Common;
import br.com.smartverse.gonthera.cli.service.common.GenerateSQL;
import com.google.gson.Gson;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class GenerateSqlTest {
    @Rule
    public TemporaryFolder output = new TemporaryFolder();

    @Test
    public void manyToManyForeignKeysUseTheReferencedPrimaryKeyTypes() throws Exception {
        Properties project = new Gson().fromJson(
                "{\"entities\":["
                        + "{\"entityName\":\"author\",\"tableName\":\"bookAuthors\",\"entityFields\":["
                        + "{\"fieldName\":\"authorCode\",\"fieldProperties\":{\"fieldType\":\"int\"},\"metadata\":{\"key\":true}},"
                        + "{\"fieldName\":\"books\",\"fieldProperties\":{\"fieldType\":\"book\"},"
                        + "\"list\":true,\"relationShips\":{\"relationShip\":\"ManyToMany\"}}]},"
                        + "{\"entityName\":\"book\",\"entityFields\":["
                        + "{\"fieldName\":\"bookCode\",\"fieldProperties\":{\"fieldType\":\"uuid\"},\"metadata\":{\"key\":true}},"
                        + "{\"fieldName\":\"edition\",\"fieldProperties\":{\"fieldType\":\"edition\"},\"relationShips\":{\"relationShip\":\"ManyToOne\"}},"
                        + "{\"fieldName\":\"copyCount\",\"fieldProperties\":{\"fieldType\":\"long\"}},"
                        + "{\"fieldName\":\"cover\",\"fieldProperties\":{\"fieldType\":\"byte[]\"}},"
                        + "{\"fieldName\":\"details\",\"fieldProperties\":{\"fieldType\":\"map\"}}]},"
                        + "{\"entityName\":\"edition\",\"entityFields\":["
                        + "{\"fieldName\":\"editionCode\",\"fieldProperties\":{\"fieldType\":\"long\"},\"metadata\":{\"key\":true}}]}]}",
                Properties.class);
        project.setLanguage(Language.JAVA);

        Properties previousProject = Common.properties;
        Path previousResourcePath = Common.resourcePath;
        String sql;
        try {
            Common.properties = project;
            Common.resourcePath = output.getRoot().toPath();
            GenerateSQL.generateSql(project.getEntities());
            sql = Files.readString(Common.resourcePath.resolve("postgree.sql"));
        } finally {
            Common.properties = previousProject;
            Common.resourcePath = previousResourcePath;
        }

        assertTrue(sql, sql.contains("author_code serial"));
        assertTrue(sql, sql.contains("author_id integer,"));
        assertTrue(sql, sql.contains("book_id uuid,"));
        assertTrue(sql, sql.contains("edition_code bigserial"));
        assertTrue(sql, sql.contains("edition bigint"));
        assertTrue(sql, sql.contains("copy_count bigint"));
        assertTrue(sql, sql.contains("cover bytea"));
        assertTrue(sql, sql.contains("details jsonb"));
        assertTrue(sql, sql.contains("FOREIGN KEY (author_id) REFERENCES book_authors(author_code)"));
        assertTrue(sql, sql.contains("FOREIGN KEY (book_id) REFERENCES book(book_code)"));
        assertFalse(sql, sql.contains("FOREIGN KEY (books)"));
    }
}
