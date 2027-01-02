package de.heisluft.deobf.mappings;

import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.Map;

/**
 * MappingsBuilder provides an interface for composing new Mappings without compromising the
 * API Immutability of Mappings.
 */
public final class MappingsBuilder {

  /** The mappings populated by this builder. These are mutable, so we don't expose them. */
  private final Mappings mappings;

  /**
   * Constructs a new MappingsBuilder from the given set of old mappings. All entries are deep-copied.
   *
   * @param mappings the mappings to copy from
   */
  public MappingsBuilder(Mappings mappings) {
    this.mappings = new Mappings(mappings);
  }

  /**
   * Constructs a new MappingsBuilder instance with empty mappings.
   */
  public MappingsBuilder() {
    this.mappings = new Mappings();
  }

  /**
   * Builds the final Mappings. The returned Mappings are immutable as required in their JavaDoc, so adding new mappings
   * after building will not change their state. This also means that in the following scenario
   * <pre>
   *  MappingsBuilder b = ...;
   *  Mappings a = b.build();
   *  b.someMutatingMethod();
   *  boolean c = a.equals(b.build());
   * </pre>
   * {@code c} will be {@code false}.
   *
   * @return the built mappings
   */
  public Mappings build() {
    return new Mappings(mappings);
  }

  /**
   * Adds a package relocation.
   *
   * @param packageName the package name. It must be encoded as a regex that matches all classes beginning with it.
   * @param remappedName the relocated package name
   */
  public void addPackageRelocation(String packageName, String remappedName) {
    mappings.packages.put(packageName, remappedName);
  }

  /**
   * Add a class mapping. Existing mappings will be overridden.
   *
   * @param className the binary class name to map
   * @param remappedName the remapped name
   */
  public void addClassMapping(String className, String remappedName) {
    mappings.classes.put(className, remappedName);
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
    return mappings.getClassName(className);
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
    return mappings.classes.containsKey(className);
  }

  /**
   * Checks whether any class mapping has className as remapped name.
   *
   * @param className the binary class name to look for
   * @return whether the target is already mapped to
   */
  public boolean hasClassRevMapping(String className) {
    return mappings.classes.containsValue(className);
  }

  /**
   * Add a field mapping. The mapping will only be added if there are no other field mappings with
   * their descriptors set. Existing mappings will be overridden.
   *
   * @param className the binary name of the containing class
   * @param fieldName the field name to map
   * @param remappedName the remapped name
   *
   * @deprecated the jvm only needs uniqueness of (name + descriptor) combinations, so mappings
   * added by this mappings may be too broad. Many mapping formats do not support the fine-grained
   * method, so this method stays. If able, use
   * {@link #addFieldMapping(String, String, String, String)}.
   */
  @Deprecated
  public void addFieldMapping(String className, String fieldName, String remappedName) {
    Map<MemberData, String> cMappings = mappings.fields.computeIfAbsent(className, k -> new HashMap<>());
    if(cMappings.keySet().stream().noneMatch(md -> md.name.equals(fieldName)))
      cMappings.put(new MemberData(fieldName, Mappings.EMPTY_FIELD_DESCRIPTOR), remappedName);
  }

  /**
   * Add a field mapping. Existing mappings will be overridden. This includes field mappings without
   * descriptors.
   *
   * @param className the binary name of the containing class
   * @param fieldName the field name to map
   * @param fieldDescriptor the fields descriptor
   * @param remappedName the remapped name
   */
  public void addFieldMapping(String className, String fieldName, String fieldDescriptor, String remappedName) {
    Map<MemberData, String> cMappings = mappings.fields.computeIfAbsent(className, k -> new HashMap<>());
    cMappings.put(new MemberData(fieldName, fieldDescriptor), remappedName);
    cMappings.remove(new MemberData(fieldName, Mappings.EMPTY_FIELD_DESCRIPTOR));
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
    return mappings.getFieldName(className, fieldName, fieldDescriptor);
  }

  /**
   * Checks if the mappings contain a mapping for a specific field.
   *
   * @param className
   *     the name of the class declaring the field
   * @param fieldName
   *     the name of the field
   * @param fieldDescriptor
   *     the fields descriptor
   *
   * @return true if there is a mapping for {@code className}, false otherwise
   */
  public boolean hasFieldMapping(String className, String fieldName, String fieldDescriptor) {
    Map<MemberData, String> data = mappings.fields.getOrDefault(className, new HashMap<>());
    return data.containsKey(new MemberData(fieldName, fieldDescriptor))
        || data.containsKey(new MemberData(fieldName, Mappings.EMPTY_FIELD_DESCRIPTOR));
  }

  /**
   * Add a method mapping. Existing mappings will be overridden.
   *
   * @param className the binary name of the containing class
   * @param methodName the method name to map
   * @param methodDescriptor the methods descriptor
   * @param remappedName the remapped name
   */
  public void addMethodMapping(String className, String methodName, String methodDescriptor, String remappedName) {
    if(!mappings.methods.containsKey(className)) mappings.methods.put(className, new HashMap<>());
    mappings.methods.get(className).put(new MemberData(methodName, methodDescriptor), remappedName);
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
    return mappings.getMethodName(className, methodName, methodDescriptor);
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
    return mappings.methods.getOrDefault(className, new HashMap<>())
        .containsKey(new MemberData(methodName, methodDescriptor));
  }

  /**
   * Provides Extra Data for the given method to the mappings. Whether data will be added or overridden is specified by
   * {@link ExtraMethodDataKey#addBehaviour}.
   *
   * @param className the binary name of the containing class
   * @param methodName the method name
   * @param methodDescriptor the methods descriptor
   * @param key the data key
   * @param data the provided data
   *
   * @param <T>
   *     The type of data, determined by the key
   */
  @SuppressWarnings({"unchecked", "rawtypes"})
  public <T> void provideExtraData(
      String className,
      String methodName,
      String methodDescriptor,
      ExtraMethodDataKey<T> key,
      Collection<T> data) {
    Map<ExtraMethodDataKey<?>, LinkedHashSet<?>> extraMap = mappings.extraData
        .computeIfAbsent(className, _k -> new HashMap<>())
        .computeIfAbsent(new MemberData(methodName, methodDescriptor), _k -> new HashMap<>());
    switch (key.addBehaviour) {
      case ADD_NEW:
        LinkedHashSet raw = extraMap.computeIfAbsent(key, _k -> new LinkedHashSet<>());
        raw.addAll(data);
        break;
      case OVERRIDE:
        extraMap.put(key, new LinkedHashSet<>(data));
        break;
      default: //should never happen.
    }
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
  public <T> LinkedHashSet<T> getExtraData(String className,
                                            String methodName,
                                            String methodDescriptor,
                                            ExtraMethodDataKey<T> key) {
    return mappings.getExtraData(className, methodName, methodDescriptor, key);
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
    return mappings.hasExtraData(className, methodName, methodDescriptor, key);
  }

  /**
   * Clears all extra data of a given type.
   *
   * @param key the extra data key of which the values should be cleared
   */
  public void clearExtraData(ExtraMethodDataKey<?> key) {
    mappings.extraData.forEach((cName, memberDataMap) ->
        memberDataMap.forEach((memberData, extraDataMap) ->
            extraDataMap.remove(key)
        )
    );
  }
}
