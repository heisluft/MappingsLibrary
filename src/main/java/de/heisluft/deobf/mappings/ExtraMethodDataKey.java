package de.heisluft.deobf.mappings;

/**
 * The kinds of extra method data which can be stored within {@link Mappings}. Each entry is an
 * ordered set of Strings.
 * <br>
 * Every key defines how newly provided data is merged with existing data
 * ({@link #addBehaviour}) and what can be assumed about the mapping state of its values
 * ({@link #valueMapState}).
 *
 * @param <T> the type of data stored
 *
 * @see MappingsBuilder#provideExtraData
 * @see Mappings#getExtraData(String, String, String, ExtraMethodDataKey)
 */
public final class ExtraMethodDataKey<T> {

  /**
   * The exceptions associated with a method. Newly provided exceptions are added to the existing
   * ones. No guarantee is made whether the exception class names are mapped or unmapped.
   */
  public static final ExtraMethodDataKey<String> EXCEPTIONS =
      new ExtraMethodDataKey<>(AddBehaviour.ADD_NEW, ValueMapState.UNSPECIFIED, String.class);

  /**
   * The parameter names of a method, in the iteration order of the set. Newly provided names
   * replace the existing ones as a whole. The values are mapped names.
   */
  public static final ExtraMethodDataKey<String> PARAMETERS =
      new ExtraMethodDataKey<>(AddBehaviour.OVERRIDE, ValueMapState.MAPPED, String.class);

  /**
   * The anonymous classes associated with a method. Newly provided classes are added to the
   * existing ones. The values are unmapped class names.
   */
  public static final ExtraMethodDataKey<String> ANONYMOUS_CLASSES =
      new ExtraMethodDataKey<>(AddBehaviour.ADD_NEW, ValueMapState.UNMAPPED, String.class);

  /** How newly provided data is merged with data already present for the same method. */
  public final AddBehaviour addBehaviour;

  /** The mapping state of the value Strings stored under this key. */
  public final ValueMapState valueMapState;

  /** The type of Data stored, for instanceof and cast operations. */
  final Class<T> type;

  /**
   * Constructs a new extra data key.
   *
   * @param addBehaviour how newly provided data is merged with existing data
   * @param valueMapState the mapping state of the values
   * @param type The type of Data stored, for instanceof and cast operations.
   */
  private ExtraMethodDataKey(AddBehaviour addBehaviour, ValueMapState valueMapState, Class<T> type) {
    this.addBehaviour = addBehaviour;
    this.valueMapState = valueMapState;
    this.type = type;
  }

  /** Describes how newly provided data is merged with existing data. */
  public enum AddBehaviour {
    /**
     * New values are appended to the existing set. Values already present are not duplicated and
     * keep their original position.
     */
    ADD_NEW,
    /** The existing set is discarded and replaced by the new values. */
    OVERRIDE
  }

  /** Describes which names the values of an extra data set refer to. */
  public enum ValueMapState {
    /** Values use the original names, i.e. those before remapping. */
    UNMAPPED,
    /** Values use the remapped names, i.e. those after remapping. */
    MAPPED,
    /** Values may be unmapped or mapped. Consumers must not rely on either. */
    UNSPECIFIED
  }
}
