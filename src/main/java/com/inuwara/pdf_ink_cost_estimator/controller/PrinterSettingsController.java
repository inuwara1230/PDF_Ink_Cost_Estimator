package com.inuwara.pdf_ink_cost_estimator.controller;

import com.inuwara.pdf_ink_cost_estimator.model.printerSettings;
import com.inuwara.pdf_ink_cost_estimator.repository.PrinterSettingsRepository;
import org.springframework.http.ResponseEntity;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

@RestController
@RequestMapping("/api/settings")
public class PrinterSettingsController {

    private final PrinterSettingsRepository repository;

    public PrinterSettingsController(PrinterSettingsRepository repository) {
        this.repository = repository;
    }

    // ---------- helpers ----------

    private static ResponseEntity<Map<String, Object>> reply(int status, String message, Long id) {
        Map<String, Object> body = new HashMap<>();
        body.put("message", message);
        if (id != null) body.put("id", id);
        return ResponseEntity.status(status).body(body);
    }

    private List<printerSettings> allSorted() {
        List<printerSettings> list = new ArrayList<>(repository.findAll());
        list.sort(Comparator.comparing(printerSettings::getId));
        return list;
    }

    private String resolveName(String raw) {
        if (raw == null || raw.trim().isEmpty()) return "Printer " + (repository.count() + 1);
        return raw.trim();
    }

    private boolean nameTaken(String name, Long ignoreId) {
        return repository.findAll().stream().anyMatch(p ->
                p.getPrinterName() != null
                && p.getPrinterName().equalsIgnoreCase(name)
                && (ignoreId == null || !p.getId().equals(ignoreId)));
    }

    /** Shop details and paper prices belong to the shop, not to one printer, so every printer shares them. */
    private void syncShared(printerSettings src) {
        List<printerSettings> others = new ArrayList<>();
        for (printerSettings o : repository.findAll()) {
            if (o.getId().equals(src.getId())) continue;
            o.setShopName(src.getShopName());
            o.setShopAddress(src.getShopAddress());
            o.setShopContact(src.getShopContact());
            o.setA4Cost(src.getA4Cost());
            o.setA3Cost(src.getA3Cost());
            o.setA5Cost(src.getA5Cost());
            o.setLegalCost(src.getLegalCost());

            List<printerSettings.CustomPaper> copy = new ArrayList<>();
            for (printerSettings.CustomPaper cp : src.getCustomPapers()) {
                printerSettings.CustomPaper n = new printerSettings.CustomPaper();
                n.setName(cp.getName());
                n.setAreaInPoints(cp.getAreaInPoints());
                n.setPrice(cp.getPrice());
                copy.add(n);
            }
            o.getCustomPapers().clear();
            o.getCustomPapers().addAll(copy);
            others.add(o);
        }
        if (!others.isEmpty()) repository.saveAll(others);
    }

    // ---------- endpoints ----------

    /** Every saved printer, oldest first. */
    @GetMapping("/all")
    @Transactional(readOnly = true)
    public List<printerSettings> getAll() {
        return allSorted();
    }

    /** Kept for compatibility: the first printer. */
    @GetMapping("/get")
    @Transactional(readOnly = true)
    public ResponseEntity<printerSettings> getSettings() {
        return allSorted().stream().findFirst().map(ResponseEntity::ok).orElse(ResponseEntity.notFound().build());
    }

    @GetMapping("/get/{id}")
    @Transactional(readOnly = true)
    public ResponseEntity<printerSettings> getOne(@PathVariable Long id) {
        return repository.findById(id).map(ResponseEntity::ok).orElse(ResponseEntity.notFound().build());
    }

    @PostMapping("/create")
    @Transactional
    public ResponseEntity<Map<String, Object>> createSettings(@RequestBody printerSettings newSettings) {
        String name = resolveName(newSettings.getPrinterName());
        if (nameTaken(name, null)) {
            return reply(400, "A printer named \"" + name + "\" already exists.", null);
        }
        try {
            newSettings.setId(null);
            newSettings.setPrinterName(name);
            newSettings.setUserId("default_user");
            printerSettings saved = repository.save(newSettings);
            syncShared(saved);
            return reply(200, "Printer saved.", saved.getId());
        } catch (Exception e) {
            e.printStackTrace();
            return reply(500, "Failed to create printer.", null);
        }
    }

    @PutMapping("/update/{id}")
    @Transactional
    public ResponseEntity<Map<String, Object>> updateSettings(@PathVariable Long id,
                                                              @RequestBody printerSettings updated) {
        Optional<printerSettings> existing = repository.findById(id);
        if (existing.isEmpty()) {
            return reply(404, "That printer no longer exists. Please save it as a new printer.", null);
        }

        String name = resolveName(updated.getPrinterName());
        if (nameTaken(name, id)) {
            return reply(400, "A printer named \"" + name + "\" already exists.", null);
        }

        try {
            printerSettings s = existing.get();

            s.setPrinterName(name);
            s.setPrinterType(updated.getPrinterType());
            s.setIsoCoveragePercentage(updated.getIsoCoveragePercentage());
            s.setColorCapability(updated.getColorCapability());
            s.setBlackPrice(updated.getBlackPrice());
            s.setBlackYield(updated.getBlackYield());
            s.setCyanPrice(updated.getCyanPrice());
            s.setCyanYield(updated.getCyanYield());
            s.setMagentaPrice(updated.getMagentaPrice());
            s.setMagentaYield(updated.getMagentaYield());
            s.setYellowPrice(updated.getYellowPrice());
            s.setYellowYield(updated.getYellowYield());

            s.setA4Cost(updated.getA4Cost());
            s.setA3Cost(updated.getA3Cost());
            s.setA5Cost(updated.getA5Cost());
            s.setLegalCost(updated.getLegalCost());

            s.setMarkupPercentage(updated.getMarkupPercentage());
            s.setMinimumFee(updated.getMinimumFee());
            s.setFinishingCost(updated.getFinishingCost());

            s.setShopName(updated.getShopName());
            s.setShopAddress(updated.getShopAddress());
            s.setShopContact(updated.getShopContact());

            s.setCustomPapers(updated.getCustomPapers());

            repository.save(s);
            syncShared(s);
            return reply(200, "Printer saved.", s.getId());
        } catch (Exception e) {
            e.printStackTrace();
            return reply(500, "Failed to update printer.", null);
        }
    }

    @DeleteMapping("/delete/{id}")
    @Transactional
    public ResponseEntity<String> deletePrinter(@PathVariable Long id) {
        if (!repository.existsById(id)) {
            return ResponseEntity.status(404).body("Printer not found.");
        }
        try {
            repository.deleteById(id);
            return ResponseEntity.ok("Printer deleted.");
        } catch (Exception e) {
            e.printStackTrace();
            return ResponseEntity.internalServerError().body("Failed to delete printer.");
        }
    }

    /** Removes every printer (the "Reset all settings" button). */
    @DeleteMapping("/clear")
    @Transactional
    public ResponseEntity<String> clearSettings() {
        try {
            if (repository.count() > 0) {
                repository.deleteAll();
                return ResponseEntity.ok("All printers cleared from the database.");
            }
            return ResponseEntity.ok("No saved settings found to clear.");
        } catch (Exception e) {
            e.printStackTrace();
            return ResponseEntity.internalServerError().body("Failed to clear settings from the database.");
        }
    }
}