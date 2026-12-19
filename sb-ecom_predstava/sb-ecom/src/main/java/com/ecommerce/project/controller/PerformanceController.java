package com.ecommerce.project.controller;

import com.ecommerce.project.config.AppConstants;
import com.ecommerce.project.model.PerformanceStatus;
import com.ecommerce.project.payload.*;
import com.ecommerce.project.service.PerformanceService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.time.LocalDate;
import java.util.Map;


@RestController
@RequestMapping("/api")
@Validated
public class PerformanceController {

    @Autowired
    PerformanceService performanceService;

    @PostMapping("/admin/show/{showId}/hall/{hallId}/performance")
    public ResponseEntity<PerformanceDTO> addPerformance(@Valid @RequestBody PerformanceDTO performanceDTO,
                                                     @PathVariable Long showId,
                                                         @PathVariable Long hallId) {
        PerformanceDTO savedPerformanceDTO = performanceService.addPerformance(showId, hallId, performanceDTO);

        return  new ResponseEntity<>(savedPerformanceDTO, HttpStatus.CREATED);
    }



    @GetMapping("/public/performances")
    public ResponseEntity<PerformanceResponse> getAllPerformance() {
        PerformanceResponse performanceResponse = performanceService.getAllPerformances();
        return new ResponseEntity<>(performanceResponse, HttpStatus.OK);
    }

//    @GetMapping("/public/performances/keyword/{keyword}")
//    public ResponseEntity<PerformanceResponse> getPerformanceByKeyword(@PathVariable String keyword) {
//        PerformanceResponse performanceResponse = performanceService.searchPerformanceByKeyword(keyword);
//        return new ResponseEntity<>(performanceResponse, HttpStatus.FOUND);
//    }

    @GetMapping("/public/categories/{categoryId}/performances")
    public ResponseEntity<PerformanceResponse> getPerformanceByCategory(@PathVariable Long categoryId) {
        PerformanceResponse performanceResponse = performanceService.searchByCategory(categoryId);

        return new ResponseEntity<>(performanceResponse, HttpStatus.OK);
    }


    @GetMapping("/public/performances/all")
    public ResponseEntity<PerformanceResponse> getPerformanceByAll(
            @RequestParam(name = "pageNumber", defaultValue = AppConstants.PAGE_NUMBER,required = false)@Min(0) Integer pageNumber,
            @RequestParam(name = "pageSize", defaultValue = AppConstants.PAGE_SIZE, required = false)@Min(1) @Max(100) Integer pageSize,
            @RequestParam(name = "category",required = false) String category,
            @RequestParam(required = false) String showId,
            @RequestParam(defaultValue = AppConstants.SORT_PERFORMANCE_BY, required = false) String sortBy,
            @RequestParam(defaultValue = AppConstants.SORT_DIR, required = false) String sortDir,
            @RequestParam(required = false) String name ){

        PerformanceResponse performanceResponse = performanceService.getPerformancesByAll(pageNumber, pageSize, category, showId, sortBy, sortDir, name);

        return  new ResponseEntity<>(performanceResponse, HttpStatus.OK);
    }

    @PutMapping("/admin/performance/{performanceId}")
    public ResponseEntity<PerformanceDTO> updatePerformance(@Valid @RequestBody PerformanceDTO performanceDTO,
                                                        @PathVariable Long performanceId) {

        PerformanceDTO updatedPerformanceDTO = performanceService.updatePerformance(performanceDTO, performanceId);

        return new ResponseEntity<>(updatedPerformanceDTO, HttpStatus.OK);
    }

    // PatchMapping updateMethod
    @PatchMapping("/admin/performance/{performanceId}")
    public ResponseEntity<PerformanceDTO> updatePerformance(@RequestBody Map<String, Object> patchPayLoad,
                                                            @PathVariable Long performanceId) {

        PerformanceDTO updatedPerformanceDTO = performanceService.patchedUpdatePerformance(performanceId, patchPayLoad);

        return new ResponseEntity<>(updatedPerformanceDTO, HttpStatus.OK);
    }

    @DeleteMapping("/admin/performance/{performanceId}")
    public ResponseEntity<PerformanceDTO> deletePerformance(@PathVariable Long performanceId) {

        PerformanceDTO performanceDTO = performanceService.deletePerformance(performanceId);

        return new ResponseEntity<PerformanceDTO>(performanceDTO, HttpStatus.OK);
    }

    @PutMapping("/performances/{performanceId}/image")
    public ResponseEntity<PerformanceDTO> updatePerformanceImage(@PathVariable Long performanceId,
                                                                 @RequestParam("image")MultipartFile image) throws IOException {

        PerformanceDTO updatedPerformance = performanceService.updatePerformanceImage(performanceId, image);
        return new ResponseEntity<>(updatedPerformance, HttpStatus.OK);
    }

    @DeleteMapping("/performances/{performanceId}/image")
    public ResponseEntity<APIResponse> deletePerformanceImage(
            @PathVariable Long performanceId) throws IOException {

        performanceService.deletePerformanceImage(performanceId);

        return ResponseEntity.ok(
                new APIResponse("Fotografija je uspješno obrisana.", true)
        );
    }

    @GetMapping("/admin/performances")
    public ResponseEntity<PerformanceResponse> getAllPerformancesForAdmin(

            @RequestParam(
                    defaultValue = AppConstants.PAGE_NUMBER
            )
            @Min(0)
            Integer pageNumber,

            @RequestParam(
                    defaultValue = AppConstants.PAGE_SIZE
            )
            @Min(1)
            @Max(100)
            Integer pageSize,

            @RequestParam(
                    defaultValue = AppConstants.SORT_PERFORMANCE_BY
            )
            String sortBy,

            @RequestParam(
                    defaultValue = AppConstants.SORT_DIR
            )
            String sortDir,

            @RequestParam(required = false)
            String name,

            @RequestParam(required = false)
            Long hallId,

            @RequestParam(required = false)
            PerformanceStatus status,

            @RequestParam(required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
            LocalDate dateFrom,

            @RequestParam(required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
            LocalDate dateTo

    ) {

        PerformanceResponse performanceResponse =
                performanceService.getAllPerformances(
                        pageNumber,
                        pageSize,
                        sortBy,
                        sortDir,
                        name,
                        hallId,
                        status,
                        dateFrom,
                        dateTo
                );

        return ResponseEntity.ok(performanceResponse);
    }



    @GetMapping("/admin/performances/{performanceId}/details")
    public ResponseEntity<AdminPerformanceDetailsDTO>
    getAdminPerformanceDetails(
            @PathVariable Long performanceId
    ) {

        AdminPerformanceDetailsDTO response =
                performanceService.getAdminPerformanceDetails(
                        performanceId
                );

        return ResponseEntity.ok(response);
    }


    @GetMapping("/admin/performances/{performanceId}/buyers")
    public ResponseEntity<PerformanceBuyerResponse>
    getPerformanceBuyers(

            @PathVariable Long performanceId,

            @RequestParam(defaultValue = "0")
            @Min(0) Integer pageNumber,

            @RequestParam(defaultValue = "10")
            @Min(1) @Max(100) Integer pageSize,

            @RequestParam(defaultValue = "")
            String search
    ) {

        PerformanceBuyerResponse response =
                performanceService.getPerformanceBuyers(
                        performanceId,
                        pageNumber,
                        pageSize,
                        search
                );

        return ResponseEntity.ok(response);
    }
}






































