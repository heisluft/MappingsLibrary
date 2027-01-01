package de.heisluft.deobf.mappings;

//TODO: Document
public enum ExtraDataKey {
  EXCEPTIONS(AddBehaviour.ADD, ValueMapState.UNSPECIFIED),
  PARAMETERS(AddBehaviour.OVERRIDE, ValueMapState.MAPPED),
  ANONYMOUS_CLASSES(AddBehaviour.ADD, ValueMapState.UNMAPPED);

  public final AddBehaviour addBehaviour;
  public final ValueMapState valueMapState;

  ExtraDataKey(AddBehaviour addBehaviour, ValueMapState valueMapState) {
    this.addBehaviour = addBehaviour;
    this.valueMapState = valueMapState;
  }

  public enum AddBehaviour {
    ADD, OVERRIDE
  }

  public enum ValueMapState {
    UNMAPPED, MAPPED, UNSPECIFIED
  }

}
