package com.fleet.logistics.controller;

import com.fleet.logistics.model.CustomerInquiry;
import com.fleet.logistics.repository.CustomerInquiryRepository;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.*;

@RestController
@RequestMapping("/api/inquiries")
public class InquiryController {

    private final CustomerInquiryRepository repo;

    public InquiryController(CustomerInquiryRepository repo) {
        this.repo = repo;
    }

    @GetMapping
    public List<CustomerInquiry> all() {
        return repo.findAll();
    }

    @PostMapping
    public ResponseEntity<?> create(@RequestBody Map<String, String> body) {
        String name = body.getOrDefault("customerName", "Mteja").trim();
        String question = body.getOrDefault("question", "").trim();
        if (question.isEmpty()) {
            return ResponseEntity.badRequest().body(Map.of("error", "Andika swali kwanza."));
        }
        CustomerInquiry inq = new CustomerInquiry();
        inq.setCustomerName(name);
        inq.setQuestion(question);
        return ResponseEntity.ok(repo.save(inq));
    }
}