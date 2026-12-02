package com.odontorisas.service.treatmentplan;

import com.odontorisas.service.BusinessException;
import org.springframework.http.HttpStatus;

import java.util.Map;

/** Finalizar exige todos los ítems realizados (409); dice cuántos faltan (design.md D3). */
public class PendingItemsException extends BusinessException {

    private final int pendingItems;

    public PendingItemsException(int pendingItems) {
        super("Faltan " + pendingItems + (pendingItems == 1 ? " ítem" : " ítems") + " por realizar: el plan no se puede "
            + "finalizar todavía.", HttpStatus.CONFLICT, "treatment-plan-pending-items");
        this.pendingItems = pendingItems;
    }

    @Override
    public Map<String, Object> getProperties() {
        return Map.of("pendingItems", pendingItems);
    }
}
