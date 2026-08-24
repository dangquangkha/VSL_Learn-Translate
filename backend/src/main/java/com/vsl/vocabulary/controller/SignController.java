package com.vsl.vocabulary.controller;

import com.vsl.vocabulary.dto.SignDetailDTO;
import com.vsl.vocabulary.dto.TopicGroupDTO;
import com.vsl.vocabulary.service.SignService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/signs")
public class SignController {

    private final SignService signService;

    public SignController(SignService signService) {
        this.signService = signService;
    }

    @GetMapping
    public ResponseEntity<SignsResponse> getAllSigns() {
        List<TopicGroupDTO> topics = signService.getAllSigns();
        return ResponseEntity.ok(new SignsResponse(topics));
    }

    @GetMapping("/{code}")
    public ResponseEntity<SignDetailDTO> getSignDetail(@PathVariable String code) {
        return ResponseEntity.ok(signService.getSignDetailOrThrow(code));
    }

    public record SignsResponse(List<TopicGroupDTO> topics) {}
}
