package com.hunterbuddy.behavior.farmer.logistics;

import java.util.function.BooleanSupplier;
import java.util.function.Supplier;

public final class LogisticsRequest {
    private int requiredFlightWear;
    private Supplier<String> materialSite = () -> "";
    private String equipmentPrefix = "logistics";
    private BooleanSupplier evacuationRequested = () -> false;

    public int requiredFlightWear() { return requiredFlightWear; }
    public String materialSite() { return materialSite.get(); }
    public boolean evacuationRequested() { return evacuationRequested.getAsBoolean(); }
    public void requireFlightWear(int wear) { requiredFlightWear = wear; }
    public void trackMaterialSite(Supplier<String> site) { materialSite = site; }
    public void useEquipmentPrefix(String prefix) { equipmentPrefix = prefix; }
    public void evacuateWhen(BooleanSupplier requested) { evacuationRequested = requested; }

    public String equipmentName(String role) {
        return equipmentPrefix + (role.equals(LogisticsRoles.CHEST) ? "-chest" : "-box-" + role);
    }
}
