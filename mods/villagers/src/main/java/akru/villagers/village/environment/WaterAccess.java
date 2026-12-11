package akru.villagers.village.environment;

public enum WaterAccess {
	NONE("Wells only"), LAKE("Ponds and lakes"), RIVER("A river"), COAST("The sea");

	private final String displayName;

	WaterAccess(String displayName) {
		this.displayName = displayName;
	}

	public String displayName() {
		return displayName;
	}
}
