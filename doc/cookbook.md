# globs-csv cookbook

`org.globsframework:globs-csv` — import and export Globs as CSV (commons-csv), Excel (apache-poi) and
fixed-width text, all driven by a `GlobType` rather than by a per-file parser. Read the core cookbook first
(declaring a type, set/unset). Every snippet is executed by
`src/test/java/org/globsframework/csv/doc/CookbookTest.java`: keep the two in sync.

```java
import org.globsframework.csv.ImportFile;
import org.globsframework.csv.ExportBySize;
import org.globsframework.csv.annotation.*;   // CsvHeader, ExportColumnSize, ReNamedExport, …
```

## Importing a delimited file

The header line names the columns; each name is matched to a field of the type — by field name first, or by
the core `FieldName` annotation when the header does not match the Java name:

```java
public static final StringField NAME = builder.declareStringField("name", FieldName.create("nom"));  // header "nom" → field "name"
```

```java
ImportFile importFile = new ImportFile();
importFile.withSeparator(',');
importFile.importContent(reader, glob -> process(glob), Person.TYPE);   // one Glob per line
```

The builder carries the dialect: `withSeparator`, `withQuoteChar`, `withCharSet` (or
`createReaderWithBomCheck(inputStream, charset)`, which honours a BOM), `trim()`, `withHeader(headers)` to
supply a header the file does not have, `withHeaderResolver` for a custom name → field mapping,
`asExcel()` / `createExcel(inputStream, type)` for a `.xlsx`, `importContentExcel(inputStream, consumer, type)`.

Without a `GlobType`, the header itself builds one:

```java
GlobType type = ImportFile.extractHeader(inputStream, ',');              // just the header line
ImportFile.Importer importer = new ImportFile().create(reader);          // type inferred from the header
GlobType inferred = importer.getType();
importer.consume(glob -> process(glob));                                // Importer.consume(Consumer<Glob>)
```

## Fixed-width, multi-type files

A file can be a sequence of *different* record types, each recognized by its line prefix (`CsvHeader`) and
cut at declared column sizes (`ExportColumnSize`):

```
TYPE_Ava1va2
TYPE_Bvb11vb12
TYPE_Bvb21vb22
```

```java
typeA = builder.declareGlobField("typeA", () -> TypeA.TYPE, CsvHeader.create("TYPE_A"), ExportColumnSize.create(6));
typeB = builder.declareGlobArrayField("typeB", () -> TypeB.TYPE, CsvHeader.create("TYPE_B"), ExportColumnSize.create(6));
val1  = builder.declareStringField("val1", ExportColumnSize.create(3));
```

```java
ImportFile.Importer multi = new ImportFile().createMulti(new StringReader(data), Root.TYPE);
List<Glob> roots = new ArrayList<>();
multi.consume(roots::add);                 // 2 roots: each TYPE_A opens one, following TYPE_B lines fill its array
```

`withLeftPadding()` / `withRightPadding()` say which side the padding is on, and
`filterLineOnFixSizeOnly(match)` drops the lines that are not records.

## Exporting

```java
ExportBySize exportBySize = new ExportBySize();
exportBySize.withSeparator(',');
exportBySize.export(Stream.of(glob1, glob2), writer);          // data rows only: "1,foo,1.5\n2,bar,2.5\n"
exportBySize.exportHeader(Person.TYPE, writer);               // the header line: "id,name,score\n"
exportBySize.exportMulti(Root.TYPE, roots.stream(), writer);  // the multi-type shape above
```

`excludeField(field)` and `filterBy(names...)` restrict the columns, `named(name)` selects which
`NamedExport` column set to use, and the exporter-level defaults (`setDefaultDateFormat`,
`setDefaultDoubleFormat`, `setBooleanValue(trueValue, falseValue)`) are overridden per field by annotation.

## Annotations

| Annotation | Effect |
| --- | --- |
| `CsvHeader(name, firstLineIsHeader)` | line prefix identifying this record type |
| `ExportColumnSize(size)` | column width, for both reading and writing fixed-width |
| `ExportDateFormat(format, zoneId)` | pattern used for a date/time field |
| `ExportDoubleFormat(format, decimalSeparator)` | number formatting |
| `ExportBooleanFormat(true, false)` | what a boolean is written as |
| `CsvSeparator` / `CsvValueSeparator` | field separator, and the separator inside a multi-value field |
| `NamedExport(names...)` | named column sets a field belongs to, for `named()`-filtered exports |
| `ReNamedExport` | aliases used for the **exported** header name, plus a default value |
| `ImportEmptyStringHasEmptyStringFormat` | an empty cell reads as `""` rather than as unset |

All registered in `AllCsvAnnotations`.

## Reformatting on the fly

`RealReformater(fromType, fieldMapping)` builds a new `GlobType` and a `transform(Glob)` from a *Glob*
description of the mapping (`FieldMappingType`): each entry says where a target field comes from — another
field (`FromType`, with a default value and a chain of formatters), a template over several fields, a sum, a
join, a lookup table, or an override. Since the description is itself Globs, it can be read from JSON
instead of compiled in.

## Pitfalls

- An empty cell leaves the field **unset**; use `ImportEmptyStringHasEmptyStringFormat` when `""` must be
  read as an empty string.
- The import header match is by field name, or by core's `FieldName` annotation; an unknown column is
  ignored, a missing column leaves the field unset.
- `export(...)` writes data rows only — call `exportHeader(type, writer)` first if the file needs a header
  line.
- Excel goes through `asExcel()` / `createExcel` / `importContentExcel` — the `.xlsx` must be read from an
  `InputStream`, not a `Reader`.
