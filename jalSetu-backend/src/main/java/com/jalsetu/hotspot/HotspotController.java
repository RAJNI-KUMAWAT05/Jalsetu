package com.jalsetu.hotspot;

import com.jalsetu.common.ApiResponse;
import com.jalsetu.hotspot.HotspotDtos.*;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/hotspots")
@RequiredArgsConstructor
public class HotspotController {

    private final HotspotScoringService hotspotScoringService;

    @GetMapping
    public ResponseEntity<ApiResponse<List<HotspotResponse>>> list() {
        return ResponseEntity.ok(ApiResponse.ok(hotspotScoringService.getAllHotspots()));
    }

    @GetMapping("/stats")
    public ResponseEntity<ApiResponse<HotspotStats>> stats() {
        return ResponseEntity.ok(ApiResponse.ok(hotspotScoringService.getStats()));
    }

    @PostMapping("/recalculate")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<ApiResponse<List<HotspotResponse>>> recalculate() {
        return ResponseEntity.ok(ApiResponse.ok("Hotspot scores recalculated", hotspotScoringService.recalculateHotspots()));
    }
}
