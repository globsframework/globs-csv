package org.globsframework.csv.doc;

import org.globsframework.core.metamodel.GlobType;
import org.globsframework.core.metamodel.GlobTypeBuilder;
import org.globsframework.core.metamodel.GlobTypeBuilderFactory;
import org.globsframework.core.metamodel.annotations.FieldName;
import org.globsframework.core.metamodel.annotations.KeyField;
import org.globsframework.core.metamodel.fields.DoubleField;
import org.globsframework.core.metamodel.fields.GlobArrayField;
import org.globsframework.core.metamodel.fields.GlobField;
import org.globsframework.core.metamodel.fields.IntegerField;
import org.globsframework.core.metamodel.fields.StringField;
import org.globsframework.core.model.Glob;
import org.globsframework.csv.ExportBySize;
import org.globsframework.csv.ImportFile;
import org.globsframework.csv.annotation.CsvHeader;
import org.globsframework.csv.annotation.ExportColumnSize;
import org.junit.Test;

import java.io.ByteArrayInputStream;
import java.io.StringReader;
import java.io.StringWriter;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;

import static org.junit.Assert.*;

/**
 * Executes the snippets and claims of {@code doc/cookbook.md}. When one of them changes, change the
 * other.
 */
public class CookbookTest {

    public static class Person {
        public static final GlobType TYPE;
        public static final IntegerField ID;
        public static final StringField NAME;
        public static final DoubleField SCORE;

        static {
            GlobTypeBuilder builder = GlobTypeBuilderFactory.create("Person");
            ID = builder.declareIntegerField("id", KeyField.ZERO);
            NAME = builder.declareStringField("name", FieldName.create("nom"));
            SCORE = builder.declareDoubleField("score");
            TYPE = builder.build();
        }
    }

    public static class Root {
        public static final GlobType TYPE;
        public static final GlobField<TypeA> typeA;
        public static final GlobArrayField<TypeB> typeB;

        static {
            GlobTypeBuilder builder = GlobTypeBuilderFactory.create("Root");
            typeA = builder.declareGlobField("typeA", () -> TypeA.TYPE,
                    CsvHeader.create("TYPE_A"), ExportColumnSize.create(6));
            typeB = builder.declareGlobArrayField("typeB", () -> TypeB.TYPE,
                    CsvHeader.create("TYPE_B"), ExportColumnSize.create(6));
            TYPE = builder.build();
        }
    }

    public static class TypeA {
        public static final GlobType TYPE;
        public static final StringField val1;
        public static final StringField val2;

        static {
            GlobTypeBuilder builder = GlobTypeBuilderFactory.create("TypeA");
            val1 = builder.declareStringField("val1", ExportColumnSize.create(3));
            val2 = builder.declareStringField("val2", ExportColumnSize.create(3));
            TYPE = builder.build();
        }
    }

    public static class TypeB {
        public static final GlobType TYPE;
        public static final StringField val1;
        public static final StringField val2;

        static {
            GlobTypeBuilder builder = GlobTypeBuilderFactory.create("TypeB");
            val1 = builder.declareStringField("val1", ExportColumnSize.create(4));
            val2 = builder.declareStringField("val2", ExportColumnSize.create(4));
            TYPE = builder.build();
        }
    }

    @Test
    public void importDelimitedWithHeader() throws Exception {
        ImportFile importFile = new ImportFile();
        importFile.withSeparator(',');
        List<Glob> imports = new ArrayList<>();
        importFile.importContent(new StringReader("id,nom,score\n1,foo,1.5\n2,bar,2.5\n"),
                imports::add, Person.TYPE);
        assertEquals(2, imports.size());
        assertEquals(1, imports.get(0).get(Person.ID).intValue());
        assertEquals("foo", imports.get(0).get(Person.NAME));   // header "nom" matched via ReNamedExport
        assertEquals(2.5, imports.get(1).get(Person.SCORE), 0.0001);
    }

    @Test
    public void headerBuildsTheType() throws Exception {
        GlobType type = ImportFile.extractHeader(
                new ByteArrayInputStream("a,b,c\n1,2,3\n".getBytes(StandardCharsets.UTF_8)), ',');
        assertNotNull(type.getField("a"));
        assertNotNull(type.getField("b"));

        ImportFile.Importer importer = new ImportFile().withSeparator(',').create(new StringReader("x,y\n1,2\n3,4\n"));
        assertNotNull(importer.getType().getField("x"));
        List<Glob> globs = new ArrayList<>();
        importer.consume(globs::add);
        assertEquals(2, globs.size());
    }

    @Test
    public void exportDelimitedRoundTrips() throws Exception {
        Glob foo = Person.TYPE.instantiate().set(Person.ID, 1).set(Person.NAME, "foo").set(Person.SCORE, 1.5);
        ExportBySize exportBySize = new ExportBySize();
        exportBySize.withSeparator(',');
        StringWriter writer = new StringWriter();
        exportBySize.export(Stream.of(foo), writer);
        String data = writer.toString();
        assertEquals("1,foo,1.5\n", data);   // export() writes data rows only

        StringWriter headerWriter = new StringWriter();
        exportBySize.exportHeader(Person.TYPE, headerWriter);
        String csv = headerWriter.toString() + data;
        assertTrue(csv, csv.startsWith("id,name,score"));

        List<Glob> back = new ArrayList<>();
        new ImportFile().withSeparator(',').importContent(new StringReader(csv), back::add, Person.TYPE);
        assertEquals(1, back.size());
        assertEquals("foo", back.get(0).get(Person.NAME));
    }

    @Test
    public void multiTypeFixedWidthRoundTrips() {
        String data =
                """
                        TYPE_Ava1va2
                        TYPE_Bvb11vb12
                        TYPE_Bvb21vb22
                        TYPE_A a1 a2
                        """;
        ImportFile.Importer multi = new ImportFile().createMulti(new StringReader(data), Root.TYPE);
        List<Glob> roots = new ArrayList<>();
        multi.consume(roots::add);
        assertEquals(2, roots.size());
        assertEquals("va1", roots.get(0).get(Root.typeA).get(TypeA.val1));
        assertEquals(2, roots.get(0).getOrEmpty(Root.typeB).length);
        assertEquals("vb12", roots.get(0).getOrEmpty(Root.typeB)[0].get(TypeB.val2));

        ExportBySize exportBySize = new ExportBySize();
        exportBySize.withLeftPadding();
        StringWriter writer = new StringWriter();
        exportBySize.exportMulti(Root.TYPE, roots.stream(), writer);
        assertEquals(data, writer.toString());
    }
}
