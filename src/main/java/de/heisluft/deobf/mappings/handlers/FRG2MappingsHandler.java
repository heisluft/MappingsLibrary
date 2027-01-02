package de.heisluft.deobf.mappings.handlers;

import de.heisluft.deobf.mappings.ExtraMethodDataKey;
import de.heisluft.deobf.mappings.Mappings;
import de.heisluft.deobf.mappings.MappingsBuilder;
import de.heisluft.deobf.mappings.MappingsHandler;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * A mappings handler that is able to read and write FRG2 mappings.
 * These contain the following entries:
 * Class Mappings
 * Field Mappings with Descriptors
 * Method Mappings
 * Method Exception Data
 * <br>
 * It can serialize class and member names containing <code>' '</code>, <code>'\r'</code> and <code>'\n'</code>, which
 * some obfucators use to specifically trip up mappings, by escaping these
 * sequences using '\' as the escape character. "\\" denotes a literal backslash. It also features more warnings for
 * input likely to get misparsed.
 */
public final class FRG2MappingsHandler implements MappingsHandler {

  private static final int FRG2_ENTITY_CLASS_NAME_INDEX = 0;
  private static final int FRG2_MAPPED_CLASS_NAME_INDEX = 1;
  private static final int FRG2_MEMBER_NAME_INDEX = 1;
  private static final int FRG2_MEMBER_DESC_INDEX = 2;
  private static final int FRG2_MEMBER_MAPPED_NAME_INDEX = 3;
  private static final int FRG2_METHOD_EXCEPTIONS_INDEX = 4;
  private static final int FRG2_ANONYMOUS_CLASS_INDEX = 5;

  @Override
  public Mappings parseMappings(Path input) throws IOException {
    MappingsBuilder builder = new MappingsBuilder();
    try(Stream<String> stream = Files.lines(input)) {
      AtomicInteger counter = new AtomicInteger();
      stream.forEach(line -> processLine(parseLine(line, counter.incrementAndGet()), counter.get(), builder));
    }
    return builder.build();
  }


  private static List<String> parseLine(String s, int lineNumber) {
    List<String> words = new ArrayList<>();
    StringBuilder word = new StringBuilder();
    for (int i = 0; i < s.length(); i++) {
      char c = s.charAt(i);
      if (c == ' ') {
        if (word.length() == 0) warn("Empty word", lineNumber, i + 1);
        words.add(word.toString());
        word.setLength(0);
      } else if (c != '\\') {
        word.append(c);
      } else if (++i == s.length()) {
        word.append('\\');
        warn("Unfinished escape sequence", lineNumber, i);
      } else {
        char e = s.charAt(i);
        switch (e) {
          case '\\':
          case ' ': word.append(e); break;
          case 'n': word.append('\n'); break;
          case 'r': word.append('\r'); break;
          default:
            word.append('\\').append(e);
            warn("Invalid escape sequence", lineNumber, i + 1);
        }
      }
    }
    if (word.length() == 0 && !s.isEmpty()) warn("Trailing whitespace", lineNumber, s.length());
    words.add(word.toString());
    return words;
  }

  private static void processLine(List<String> line, int lineNumber, MappingsBuilder builder) {
    int len = line.size();
    if (len == 2)
      builder.addClassMapping(line.get(FRG2_ENTITY_CLASS_NAME_INDEX), line.get(FRG2_MAPPED_CLASS_NAME_INDEX));
    else if (len > FRG2_MEMBER_MAPPED_NAME_INDEX) {
      String clsName = line.get(FRG2_ENTITY_CLASS_NAME_INDEX);
      String obfName = line.get(FRG2_MEMBER_NAME_INDEX);
      String obfDesc = line.get(FRG2_MEMBER_DESC_INDEX);
      String rName = line.get(FRG2_MEMBER_MAPPED_NAME_INDEX);
      if (obfDesc.charAt(0) != '(') {
        builder.addFieldMapping(clsName, obfName, obfDesc, rName);
      } else {
        if (!";".equals(rName)) builder.addMethodMapping(clsName, obfName, obfDesc, rName);
        if (len > FRG2_METHOD_EXCEPTIONS_INDEX) {
          List<String> exClasses = Arrays.asList(line.get(FRG2_METHOD_EXCEPTIONS_INDEX).split(";"));
          if(exClasses.stream().anyMatch(s -> !s.isEmpty()))
            builder.provideExtraData(
                clsName,
                obfName,
                obfDesc,
                ExtraMethodDataKey.EXCEPTIONS,
                exClasses
            );
        }
        if (len > FRG2_ANONYMOUS_CLASS_INDEX) {
          List<String> anonClasses = Arrays.asList(line.get(FRG2_ANONYMOUS_CLASS_INDEX).split(";"));
          if (anonClasses.stream().anyMatch(s -> !s.isEmpty()))
            builder.provideExtraData(
                clsName,
                obfName,
                obfDesc,
                ExtraMethodDataKey.ANONYMOUS_CLASSES,
                anonClasses
            );
        }
      }
    } else {
      System.out.print("Not operating on line '" + lineNumber + "'!");
    }
  }

  private static void warn(String message, int line, int column) {
    System.out.println(message + " at line " + line + ":" + column);
  }

  private static String escape(String s) {
    StringBuilder sb = new StringBuilder();
    for (int i = 0; i < s.length(); i++) {
      char c = s.charAt(i);
      if (c == '\\') sb.append("\\\\");
      else if(c == '\n') sb.append("\\n");
      else if(c == ' ') sb.append("\\ ");
      else if(c == '\r') sb.append("\\r");
      else sb.append(c);
    }
    return sb.toString();
  }

  @Override
  public boolean supportsFieldDescriptors() {
    return true;
  }

  @Override
  public String fileExt() {
    return "frg2";
  }

  @Override
  public Set<ExtraMethodDataKey<?>> extraMethodDataSupported() {
    return Collections.singleton(ExtraMethodDataKey.EXCEPTIONS);
  }

  @Override
  public void writeMappings(Mappings mappings, Path to) throws IOException {
    List<String> lines = new ArrayList<>();
    mappings.forAllClasses((k, v) -> lines.add(escape(k) + " " + escape(v)));
    lines.sort(Comparator.naturalOrder());
    List<String> fLines = new ArrayList<>();
    mappings.forAllFields((clsName, obfName, obfDesc, deobfName) ->
        fLines.add(escape(clsName) + " " + escape(obfName) + " " + escape(obfDesc) + " " + escape(deobfName))
    );
    fLines.sort(Comparator.naturalOrder());
    lines.addAll(fLines);
    List<String> mLines = new ArrayList<>();
    Set<String> addedExceptions = new HashSet<>();
    Set<String> addedAnons = new HashSet<>();
    mappings.forAllMethods((clsName, obfName, obfDesc, deobfName) -> {
      StringBuilder line = new StringBuilder(
          escape(clsName) + " " + escape(obfName) + " " + escape(obfDesc) + " " + escape(deobfName)
      );
      boolean hasExceptions = mappings.hasExtraData(clsName, obfName, obfDesc, ExtraMethodDataKey.EXCEPTIONS);
      if(hasExceptions) {
        addedExceptions.add(clsName + obfName + obfDesc);
        line.append(mappings.getExtraData(clsName, obfName, obfDesc, ExtraMethodDataKey.EXCEPTIONS).stream()
            .sorted().map(FRG2MappingsHandler::escape)
            .collect(Collectors.joining(";", " ", "")));
      }
      if(mappings.hasExtraData(clsName, obfName, obfDesc, ExtraMethodDataKey.ANONYMOUS_CLASSES)) {
        addedAnons.add(clsName + obfName + obfDesc);
        line.append(mappings.getExtraData(clsName, obfName, obfDesc, ExtraMethodDataKey.ANONYMOUS_CLASSES).stream()
            .map(FRG2MappingsHandler::escape)
            .collect(Collectors.joining(";", hasExceptions ? " " : " ; ", "")));
      }
      mLines.add(line.toString());
    });
    mappings.forAllExtraData(ExtraMethodDataKey.EXCEPTIONS, (clsName, obfName, obfDesc, data) -> {
      if(addedExceptions.contains(clsName + obfName + obfDesc)) return;
      String line = escape(clsName) + " " + escape(obfName) + " " + escape(obfDesc) + " ; " + data.stream()
          .sorted().map(FRG2MappingsHandler::escape)
          .collect(Collectors.joining(";", "", ""));
      if(mappings.hasExtraData(clsName, obfName, obfDesc, ExtraMethodDataKey.ANONYMOUS_CLASSES)) {
        addedAnons.add(clsName + obfName + obfDesc);
        line += mappings.getExtraData(clsName, obfName, obfDesc, ExtraMethodDataKey.ANONYMOUS_CLASSES).stream()
            .map(FRG2MappingsHandler::escape).collect(Collectors.joining(";"));
      }
      mLines.add(line);
    });
    mappings.forAllExtraData(ExtraMethodDataKey.ANONYMOUS_CLASSES, (clsName, obfName, obfDesc, data) -> {
      if(addedAnons.contains(clsName + obfName + obfDesc)) return;
      mLines.add(escape(clsName) + " " + escape(obfName) + " " + escape(obfDesc) + " ; ; " + data.stream()
          .map(FRG2MappingsHandler::escape).collect(Collectors.joining(";", "", "")));
    });
    mLines.sort(Comparator.naturalOrder());
    lines.addAll(mLines);

    Files.write(to, lines);
  }
}
