package de.heisluft.deobf.mappings;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.PrimitiveIterator;
import java.util.function.BiConsumer;

/**
 * Mappings act as an interface for remappers of all kinds. They store information about renamed
 * methods, class names, and field names as well as lists of exceptions associated with methods.
 * <br>
 * Mappings are considered to be immutable, as there is no API exposing mutable data.
 * To create Mappings from outside the package, use {@link MappingsBuilder} instances.
 */
//TODO: evaluate mapping conversions with package relocations, exceptions, parameters and anonymous classes
public final class Mappings {

  /**
   * An invalid descriptor is used here that won't confuse {@link #remapDescriptor(String)}.
   * Fields will never actually have this type as this is disallowed per spec.
   */
  static final String EMPTY_FIELD_DESCRIPTOR = "EF";

  /**
   * A singleton instance of an empty extra data set.
   */
  private static final LinkedHashSet<String> EMPTY_DATA = new LinkedHashSet<>();

  /** All primitive binary names. Includes the empty field descriptor. */
  private static final List<String> PRIMITIVES = Arrays.asList(
      "B", "C", "D", "F", "I", "J", "S", "V", "Z", EMPTY_FIELD_DESCRIPTOR
  );

  /** All package relocations. */
  final Map<String, String> packages = new HashMap<>();

  /**
   * All Class mappings, names are jvm names ('/' as delimiter).
   * Mapped as follows: classMame -&gt; remappedClassName
   */
  final Map<String, String> classes = new HashMap<>();

  /** All field mappings mapped as follows: className -&gt; (fieldName + fieldDesc) -&gt; remappedName. */
  final Map<String, Map<MemberData, String>> fields = new HashMap<>();

  /** All method mappings mapped as follows: className -&gt; (methodName + methodDesc) -&gt; remappedName. */
  final Map<String, Map<MemberData, String>> methods = new HashMap<>();

  /**
   * All extra method data added with the mappings, mapped as follows:
   * className -&gt; (methodName + methodDesc) -&gt; extraDataKey -&gt; DataSet.
   */
  final Map<String, Map<MemberData, Map<ExtraMethodDataKey<?>, LinkedHashSet<?>>>> extraData = new HashMap<>();

  /** Mappings are not to be instantiated outside the Package, use {@link MappingsBuilder#build()}. */
  Mappings() {}

  /**
   * Clone the given mappings. Values are deep-cloned, as the backing Maps are often mutable.
   *
   * @param toClone the mappings to clone
   */
  @SuppressWarnings({"unchecked", "rawtypes"})
  Mappings(Mappings toClone) {
    packages.putAll(toClone.packages);
    classes.putAll(toClone.classes);
    toClone.fields.forEach((cName, dataMap) ->
        fields.computeIfAbsent(cName, _k -> new HashMap<>()).putAll(dataMap)
    );
    toClone.methods.forEach((cName, dataMap) ->
        methods.computeIfAbsent(cName, _k -> new HashMap<>()).putAll(dataMap)
    );
    toClone.extraData.forEach((cName, dataMap) ->
        dataMap.forEach((memberData, extraData) ->
              extraData.forEach((exDataKey, strings) -> {
                    Map<ExtraMethodDataKey<?>, LinkedHashSet<?>> extraMap = this.extraData
                        .computeIfAbsent(cName, _k -> new HashMap<>())
                        .computeIfAbsent(memberData, _k -> new HashMap<>());
                    switch (exDataKey.addBehaviour) {
                      case ADD_NEW:
                        LinkedHashSet raw = extraMap.computeIfAbsent(exDataKey, _k -> new LinkedHashSet<>());
                        raw.addAll(strings);
                        break;
                      case OVERRIDE:
                        extraMap.put(exDataKey, new LinkedHashSet<>(strings));
                        break;
                      default: //should never happen.
                    }
                  }
              )
        )
    );
  }

  /**
   * Applies a method to all package relocations.
   *
   * @param consumer the function to apply
   */
  public void forAllPackages(BiConsumer<String, String> consumer) {
    packages.forEach(consumer);
  }

  /**
   * Applies a method to all class mappings.
   *
   * @param consumer the function to apply
   */
  public void forAllClasses(BiConsumer<String, String> consumer) {
    classes.forEach(consumer);
  }

  /**
   * Applies a method to all field mappings.
   *
   * @param consumer the function to apply
   */
  public void forAllFields(MemberMappingConsumer<String> consumer) {
    fields.forEach((s, members) ->
        members.forEach((data, remapped) ->
            consumer.accept(s, data.name, data.desc, remapped)
        )
    );
  }

  /**
   * Applies a method to all method mappings.
   *
   * @param consumer the function to apply
   */
  public void forAllMethods(MemberMappingConsumer<String> consumer) {
    methods.forEach((s, members) ->
        members.forEach((data, remapped) ->
            consumer.accept(s, data.name, data.desc, remapped)
        )
    );
  }

  /**
   * Applies a method to all extra data of a given key.
   *
   * @param key the extra data type to process
   * @param consumer the function to apply
   * @param <T> The type of data, determined by the key
   */
  @SuppressWarnings({"unchecked", "rawtypes"})
  public <T> void forAllExtraData(ExtraMethodDataKey<T> key, MemberMappingConsumer<LinkedHashSet<T>> consumer) {
    extraData.forEach((s, members) ->
      members.forEach((member, extra) -> {
        if(extra.containsKey(key))
          consumer.accept(s, member.name, member.desc, new LinkedHashSet<T>((LinkedHashSet) extra.get(key)));
      })
    );
  }

  /**
   * Retrieves a mapped name for a given class, giving back the className as fallback. Use in
   * conjunction with {@link Mappings#hasClassMapping(String)}
   *
   * @param className
   *     the classes name
   *
   * @return the mapped name or className if not found
   *
   * @see Mappings#hasClassMapping(String)
   */
  public String getClassName(String className) {
    for(Map.Entry<String, String> relocation : packages.entrySet()) {
      String cNameOnly = className.contains("/") ? className.substring(className.lastIndexOf('/') + 1) : className;
      if(className.matches(relocation.getKey()))
        return relocation.getValue() + classes.getOrDefault(cNameOnly, cNameOnly);
    }
    return classes.getOrDefault(className, className);
  }

  /**
   * Retrieves a mapped name for a given field.
   *
   * @param className
   *     the name of the class containing the field
   * @param fieldName
   *     The fields name
   * @param fieldDescriptor
   *     The fields descriptor
   *
   * @return the mapped name or {@code null} if not found
   */
  public String getFieldName(String className, String fieldName, String fieldDescriptor) {
    Map<MemberData, String> fields = this.fields.getOrDefault(className, Collections.emptyMap());
    return fields.getOrDefault(
        new MemberData(fieldName, fieldDescriptor),
        fields.get(new MemberData(fieldName, EMPTY_FIELD_DESCRIPTOR))
    );
  }

  /**
   * Retrieves a mapped name for a given method.
   *
   * @param className
   *     the name of the class containing the method
   * @param methodName
   *     The methods name
   * @param methodDescriptor
   *     The methods descriptor
   *
   * @return the mapped name or {@code null} if not found
   */
  public String getMethodName(String className, String methodName, String methodDescriptor) {
    return methods.getOrDefault(className, Collections.emptyMap())
        .get(new MemberData(methodName, methodDescriptor));
  }

  /**
   * Retrieves a list of all extra data of a given key associated with a given method. Guarantees regarding the mapping
   * state of the value Strings are governed by {@link ExtraMethodDataKey#valueMapState}
   *
   * @param className
   *     the name of the class containing the method
   * @param methodName
   *     The methods name
   * @param methodDescriptor
   *     The methods descriptor
   * @param key
   *     The extra data key to query
   * @param <T>
   *     The type of data, determined by the key
   *
   * @return a set of all extra data of the given key for this method, never {@code null}
   */
  @SuppressWarnings({"unchecked", "rawtypes"})
  public <T> LinkedHashSet<T> getExtraData(
      String className,
      String methodName,
      String methodDescriptor,
      ExtraMethodDataKey<T> key) {
    return new LinkedHashSet<T>((LinkedHashSet) extraData.getOrDefault(className, Collections.emptyMap()).getOrDefault(
        new MemberData(methodName, methodDescriptor), Collections.emptyMap()
    ).getOrDefault(key, EMPTY_DATA));
  }

  /**
   * Checks if the mappings contain a mapping for a specific class name.
   *
   * @param className
   *     the class name to test for
   *
   * @return true if there is a mapping for {@code className}, false otherwise
   */
  public boolean hasClassMapping(String className) {
    return classes.containsKey(className) || packages.keySet().stream().anyMatch(className::matches);
  }

  /**
   * Checks if the mappings contain a mapping for a specific field.
   *
   * @param className
   *     the name of the class declaring the field
   * @param fieldName
   *     the name of the field
   * @param fieldDescriptor
   *     the descriptor of the field
   *
   * @return true if there is a mapping for {@code className}, false otherwise
   */
  public boolean hasFieldMapping(String className, String fieldName, String fieldDescriptor) {
    Map<MemberData, String> fields = this.fields.getOrDefault(className, Collections.emptyMap());
    return fields.containsKey(new MemberData(fieldName, fieldDescriptor))
        || fields.containsKey(new MemberData(fieldName, EMPTY_FIELD_DESCRIPTOR));
  }

  /**
   * Checks if the mappings contain a mapping for a specific method.
   *
   * @param className
   *     the name of the class declaring the method
   * @param methodName
   *     the name of the method
   * @param methodDescriptor
   *     the descriptor of the method
   *
   * @return true if there is a mapping for the method, false otherwise
   */
  public boolean hasMethodMapping(String className, String methodName, String methodDescriptor) {
    return methods.getOrDefault(className, Collections.emptyMap()).containsKey(
        new MemberData(methodName, methodDescriptor)
    );
  }

  /**
   * Checks if any extra data of a given type is available for a given method.
   *
   * @param className
   *     the name of the class declaring the method
   * @param methodName
   *     the name of the method
   * @param methodDescriptor
   *     the descriptor of the method
   * @param key
   *     the type of the extra data
   * @return true if there is any extra data of the given key available for the method, false otherwise
   */
  public boolean hasExtraData(String className, String methodName, String methodDescriptor, ExtraMethodDataKey<?> key) {
    return extraData.getOrDefault(className, new HashMap<>())
        .getOrDefault(new MemberData(methodName, methodDescriptor), Collections.emptyMap()).containsKey(key);
  }

  /**
   * Generates a reversed set of mappings. consider the mappings a-&gt;b, this generates b-&gt;a.
   * This does not generate reverse parameter mappings or "anti exceptions"
   *
   * @return the reversed (b-&gt;a) mappings
   */
  public Mappings generateReverseMappings() {
    Mappings mappings = new Mappings();
    classes.forEach((name, renamed) -> mappings.classes.put(renamed, name));
    fields.forEach((className, nameMap) -> {
      Map<MemberData, String> reversedNames = new HashMap<>();
      nameMap.forEach((nameDescTuple, renamed) -> reversedNames.put(
          new MemberData(renamed, remapDescriptor(nameDescTuple.desc)), nameDescTuple.name)
      );
      mappings.fields.put(getClassName(className), reversedNames);
    });
    methods.forEach((className, nameMap) -> {
      Map<MemberData, String> reversedNames = new HashMap<>();
      nameMap.forEach((nameDescTuple, renamed) ->
        reversedNames.put(new MemberData(renamed, remapDescriptor(nameDescTuple.desc)), nameDescTuple.name)
      );
      mappings.methods.put(getClassName(className), reversedNames);
    });
    return mappings;
  }

  /**
   * Cleans up the mappings, removing all entries mapping to themselves.
   *
   * @return the cleaned up mappings
   */
  public Mappings clean() {
    Mappings mappings = new Mappings();
    classes.entrySet().stream().filter(e -> !e.getKey().equals(e.getValue()))
        .forEach(e -> mappings.classes.put(e.getKey(), e.getValue()));
    fields.forEach((className, map) -> {
      if(map.entrySet().stream().anyMatch(e -> e.getKey().name.equals(e.getValue()))) return;
      Map<MemberData, String> values = new HashMap<>();
      map.forEach((tuple, remappedFieldName) -> {
        if(!tuple.name.equals(remappedFieldName)) values.put(tuple, remappedFieldName);
      });
      mappings.fields.put(className, values);
    });
    methods.forEach((className, map) -> {
      if(map.entrySet().stream().allMatch(e -> e.getKey().name.equals(e.getValue())
          && !extraData.containsKey(className + e.getKey()))) return;
      Map<MemberData, String> values = new HashMap<>();
      map.forEach((tuple, remappedMethodName) -> {
        if(!tuple.name.equals(remappedMethodName) || extraData.getOrDefault(className, Collections.emptyMap())
            .containsKey(new MemberData(tuple.name, tuple.desc))) values.put(tuple, remappedMethodName);
      });
      mappings.methods.put(className, values);
    });
    mappings.extraData.putAll(extraData);
    return mappings;
  }

  /**
   * Generates Mappings Mediating between these mappings and other.
   * Consider two Mappings a-&gt;b and a-&gt;c, the returned mappings represent b-&gt;c
   *
   * @param other
   *     the mappings to convert to (the a-&gt;c mappings)
   *
   * @return the resulting (b-&gt;c) mappings
   */
  public Mappings generateMediatorMappings(Mappings other) {
    Mappings mappings = new Mappings();
    classes.keySet().forEach(key -> {
      if(!classes.get(key).equals(other.classes.get(key)))
        mappings.classes.put(classes.get(key), other.classes.get(key));
    });
    fields.keySet().forEach(key -> {
      if(!other.fields.containsKey(key)) return;
      Map<MemberData, String> values = new HashMap<>();
      fields.get(key).forEach((tuple, renamedFd) -> {
        String toRenamedFd = other.fields.get(key).get(tuple);
        if(!renamedFd.equals(toRenamedFd))
          values.put(new MemberData(renamedFd, remapDescriptor(tuple.desc)), toRenamedFd);
      });
      mappings.fields.put(getClassName(key), values);
    });
    methods.keySet().forEach(key -> {
      if(!other.methods.containsKey(key)) return;
      Map<MemberData, String> values = new HashMap<>();
      methods.get(key).forEach((tuple, renamedMd) -> {
        String toRenamedMd = other.methods.get(key).get(tuple);
        if(!renamedMd.equals(toRenamedMd))
          values.put(new MemberData(renamedMd, remapDescriptor(tuple.desc)), toRenamedMd);
      });
      mappings.methods.put(getClassName(key), values);
    });
    return mappings;
  }

  /**
   * Generates Mappings Converting between these mappings and other.
   * Consider two Mappings a-&gt;b and b-&gt;c, the returned mappings represent a-&gt;c
   *
   * @param other
   *     the mappings to convert to (the b-&gt;c mappings)
   *
   * @return the resulting (a-&gt;c) mappings
   */
  public Mappings generateConversionMethods(Mappings other) {
    Mappings mappings = new Mappings();
    classes.forEach((name, renamed) -> mappings.classes.put(name, other.getClassName(renamed)));
    fields.forEach((className, nameMap) -> {
      Map<MemberData, String> otherNameMap = other.fields.getOrDefault(getClassName(className), new HashMap<>());
      Map<MemberData, String> resultingNames = new HashMap<>();
      nameMap.forEach((tuple, renamed) -> resultingNames.put(
          tuple, otherNameMap.getOrDefault(new MemberData(renamed, remapDescriptor(tuple.desc)), renamed)
      ));
      mappings.fields.put(className, resultingNames);
    });
    methods.forEach((className, nameMap) -> {
      Map<MemberData, String> otherNameMap = other.methods.getOrDefault(getClassName(className), new HashMap<>());
      Map<MemberData, String> resultingNames = new HashMap<>();
      nameMap.forEach((tuple, renamed) -> resultingNames.put(
          tuple, otherNameMap.getOrDefault(new MemberData(renamed, remapDescriptor(tuple.desc)), renamed)
      ));
      mappings.methods.put(className, resultingNames);
    });
    return mappings;
  }

  /**
   * Remaps a given descriptor with these mappings.
   *
   * @param descriptor the descriptor to remap
   * @return the remapped descriptor
   */
  public String remapDescriptor(String descriptor) {
    StringBuilder result = new StringBuilder();
    String remaining = descriptor;
    //Method descriptors start with '('
    if(descriptor.startsWith("(")) {
      // split String at ')',
      // example descriptor "(J[Ljava/lang/String;S)[I" -> ["(J[Ljava/lang/String;S", "[I"]
      String[] split = descriptor.split("\\)");
      // "(J[Ljava/lang/String;S" -> "J[Ljava/lang/String;S"
      String argsDescriptor = split[0].substring(1);
      if(argsDescriptor.isEmpty()) result.append("()");
      else {
        result.append("(");
        //Parse chars LTR
        PrimitiveIterator.OfInt iterator = argsDescriptor.chars().iterator();
        StringBuilder currentName = new StringBuilder();
        boolean inWord = false;
        while(iterator.hasNext()) {
          char c = (char) iterator.nextInt();
          if(c != 'L' && !inWord) {
            result.append(c);
            //Reference descriptors start with 'L'
          } else if(c == 'L') {
            inWord = true;
            currentName.append(c);
            // ';' marks the end of a reference type descriptor
          } else if(c == ';') {
            currentName.append(c);
            // deobfuscate the finished descriptor and append it
            result.append(remapDescriptor(currentName.toString()));
            currentName.setLength(0);
            inWord = false;
          } else currentName.append(c);
        }
        result.append(')');
      }
      //descriptor becomes the return type descriptor e.g. "(J[Ljava/lang/String;S)[I" -> [I
      remaining = split[1];
    }
    //Copy descriptor so e.g. simple [I descs can be returned easily
    String cpy = remaining;
    // strip arrays, count the dimensions for later
    int arrDim = 0;
    while(cpy.startsWith("[")) {
      arrDim++;
      cpy = cpy.substring(1);
    }
    // primitives don't need to be deobfed
    if(PRIMITIVES.contains(cpy)) return result + remaining;
    // Strip L and ; for lookup (Lmy/package/Class; -> my/package/Class)
    cpy = cpy.substring(1, cpy.length() - 1);
    // the mappings do not contain the class, no deobfuscation needed (e.g. java/lang/String...)
    if(!hasClassMapping(cpy)) return result + remaining;
    //prepend the array dimensions if any
    for(int i = 0; i < arrDim; i++) result.append('[');
    //convert deobfed class name to descriptor (my/deobfed/ClassName -> Lmy/deobfed/ClassName;)
    return result.append('L').append(getClassName(cpy)).append(';').toString();
  }
}
