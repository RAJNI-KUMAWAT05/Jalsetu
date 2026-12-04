package com.jalsetu.waterbody;

import com.jalsetu.common.ApiResponse;
import com.jalsetu.waterbody.WaterBodyDtos.WaterBodyResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/water-bodies")
@RequiredArgsConstructor
public class WaterBodyController {

    private final WaterBodyRepository waterBodyRepository;

    @GetMapping
    public ResponseEntity<ApiResponse<List<WaterBodyResponse>>> listAll() {
        List<WaterBodyResponse> bodies = waterBodyRepository.findAll()
                .stream()
                .map(WaterBodyResponse::from)
                .toList();
        return ResponseEntity.ok(ApiResponse.ok(bodies));
    }

    @GetMapping("/{id}")
    public ResponseEntity<ApiResponse<WaterBodyResponse>> getById(@PathVariable Long id) {
        WaterBody wb = waterBodyRepository.findById(id)
                .orElseThrow(() -> new com.jalsetu.common.ResourceNotFoundException("Water body not found"));
        return ResponseEntity.ok(ApiResponse.ok(WaterBodyResponse.from(wb)));
    }
}
