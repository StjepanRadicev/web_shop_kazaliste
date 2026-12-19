package com.ecommerce.project.service;

import com.ecommerce.project.exception.APIException;
import com.ecommerce.project.exception.ResourceNotFoundException;
import com.ecommerce.project.helper.JsonPatchUtils;
import com.ecommerce.project.helper.SortHelper;
import com.ecommerce.project.helper.SortValidator;
import com.ecommerce.project.model.*;
import com.ecommerce.project.payload.*;
import com.ecommerce.project.repositories.*;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import jakarta.persistence.criteria.Join;
import lombok.RequiredArgsConstructor;
import org.modelmapper.ModelMapper;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;


import java.io.File;
import java.io.IOException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.*;
import java.util.stream.Collectors;

import jakarta.persistence.criteria.Predicate;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;


@Service
@RequiredArgsConstructor
public class PerformanceServiceImpl implements PerformanceService {


    private final CartItemRepository cartItemRepository;


    private final CartService cartService;


    private final CartRepository cartRepository;


    private final PerformanceRepository performanceRepository;


    private final CategoryRepository categoryRepository;


    private final ShowRepository showRepository;


    private final SeatRepository seatRepository;


    private final PerformanceSeatRepository performanceSeatRepository;


    private final HallRepository hallRepository;


    private final  ModelMapper modelMapper;


    private final ObjectMapper objectMapper;


    private final FileService fileService;

    private final OrderItemRepository orderItemRepository;

    @PersistenceContext
    private EntityManager entityManager;


    @Value("${project.image}")
    private String path;

    @Value("${image.base.url}")
    private String imageBaseUrl;


    @Transactional
    @Override
    public PerformanceDTO addPerformance(Long showId, Long hallId,  PerformanceDTO performanceDTO) {
        Show show = showRepository.findById(showId)
                .orElseThrow(() -> new ResourceNotFoundException("Show", "showId", showId));

        Hall hall = hallRepository.findById(hallId)
                .orElseThrow(() -> new ResourceNotFoundException("Hall", "hallId", hallId));

        Performance performance = modelMapper.map(performanceDTO, Performance.class);

        LocalDateTime newStart = performance.getLocalDateTime();


        if (!newStart.isAfter(LocalDateTime.now())) {
            throw new APIException(
                    "Vrijeme početka izvedbe mora biti u budućnosti."
            );
        }

        LocalDateTime newEnd = newStart.plusMinutes(show.getDuration());

        List<Performance> overlapping = performanceRepository.findOverlappingPerformances(newStart, newEnd, hallId);

        if (!overlapping.isEmpty()) {
            String message = overlapping.stream()
                    .map(p -> "Predstava: " + p.getShow().getShowName() +
                            ", početak: " + p.getLocalDateTime())
                    .collect(Collectors.joining(" | "));

            throw new APIException("Termin se preklapa s postojećim predstavama: " + message);
        }


        // 2)  sva sjedala dvorane
        // Long hallId = savedPerformance.getHall().getHallId();
        List<Seat> seats = seatRepository.findByHall_HallId(hallId);

        if (seats.isEmpty()) {
            //throw new IllegalStateException("Hall has no seats. Create seats first.");
            throw new APIException("Hall has no seats. Create seats first.");
        }

        Integer seatNumber =  seats.size();

        // 1)
        performance.setImage("default.png");
        performance.setShow(show);
        performance.setHall(hall);
        performance.setTotalSeats(seatNumber);
        performance.setAvailableSeats(seatNumber);
        performance.setStatus(PerformanceStatus.DRAFT);

        double specialPrice = performance.getPrice()
                - ((performance.getDiscount() * 0.01) * performance.getPrice());

        specialPrice = BigDecimal.valueOf(specialPrice)
                .setScale(2, RoundingMode.HALF_UP)
                .doubleValue();

        performance.setSpecialPrice(specialPrice);
        Performance savedPerformance = performanceRepository.save(performance);




        // 3) PerformanceSeat za svako sjedalo
        List<PerformanceSeat> inventory = seats.stream().map(seat -> {
            PerformanceSeat ps = new PerformanceSeat();
            ps.setPerformance(savedPerformance);
            ps.setSeat(seat);
            ps.setStatus(PerformanceSeatStatus.AVAILABLE);
            ps.setHeldUntil(null);
            ps.setHeldByCartId(null);
            ps.setPrice(savedPerformance.getSpecialPrice());
            return ps;
        }).toList();

        performanceSeatRepository.saveAll(inventory);


        PerformanceDTO dto = modelMapper.map(savedPerformance, PerformanceDTO.class);
        System.out.println("-> -> Ime predstave " + dto.getShowName());
        dto.setCategoryName(savedPerformance.getShow().getCategory().getCategoryName());

        return dto;
    }

    @Override
    public PerformanceResponse getAllPerformances() {
        List<Performance> performances = performanceRepository.findAll();

        //Map<Long, Integer> totals = getTotalReservedQuantities();

        List<PerformanceDTO> performanceDTOS = performances.stream()
                .map(performance -> {
                    PerformanceDTO perDTO = modelMapper.map(performance, PerformanceDTO.class);
                    perDTO.setCategoryName(
                            performance.getShow().getCategory().getCategoryName()
                    );
//                    perDTO.setTotalInCarts(
//                            totals.getOrDefault(performance.getPerformanceId(),0)
//                    );
                    return perDTO;
                })
                .collect(Collectors.toList());


        PerformanceResponse performanceResponse = new PerformanceResponse();
        performanceResponse.setContent(performanceDTOS);
        return performanceResponse;
    }






    @Override
    public PerformanceResponse searchByCategory(Long categoryId) {
        Category category = categoryRepository.findById(categoryId).orElseThrow(() ->
                new ResourceNotFoundException("Category", "categoryId", categoryId));

        List<Performance> performances = performanceRepository.findByShow_Category_CategoryId(categoryId);

        List<Performance> products1 = performanceRepository.findByShow_Category_CategoryNameOrderByPriceAsc(category.getCategoryName());

//        List<ProductDTO> productDTOS = products.stream()
//                .map(product -> modelMapper.map(product, ProductDTO.class)).toList();

        List<PerformanceDTO> performanceDTOS = products1.stream()
                .map(product -> {
                    PerformanceDTO dto = modelMapper.map(product, PerformanceDTO.class);
                    dto.setCategoryName(
                            product.getShow().getCategory().getCategoryName()
                    );
                    return dto;
                })
                .toList();


        PerformanceResponse performanceResponse = new PerformanceResponse();
        performanceResponse.setContent(performanceDTOS);
        return performanceResponse;

    }

    @Override
    public PerformanceResponse getPerformancesByAll(Integer pageNumber, Integer pageSize, String category, String showId, String sortBy, String sortDir, String name) {

        SortValidator.validateSort(sortBy,sortDir);



        Specification<Performance> specification = (root, query, cb) ->{
            List<Predicate> predicates = new ArrayList<>();

            Join<Performance,Show> showJoin = root.join("show");
            Join<Show,Category> categoryJoin = showJoin.join("category");

            query.distinct(true);

            if (category != null) {
                predicates.add( cb.equal(categoryJoin.get("categoryName"), category));
            }

            if(showId != null) {
                predicates.add( cb.equal(showJoin.get("showId"), showId));
            }

            predicates.add(
                    cb.greaterThan(root.get("localDateTime"), cb.currentTimestamp())
            );

            predicates.add(
                    root.get("status").in(
                            PerformanceStatus.PUBLISHED,
                            PerformanceStatus.SOLD_OUT
                    )
            );
            

            if (name != null && !name.isBlank()) {
                predicates.add(
                        cb.like(
                                cb.lower(showJoin.get("showName")),
                                "%" + name.toLowerCase() + "%"
                        )
                );
            }
            // sort manual
            SortHelper.applySort(query, cb, root, sortBy, sortDir);

            return predicates.isEmpty()
                    ? cb.conjunction() // "true" predicate
                    : cb.and((jakarta.persistence.criteria.Predicate[]) predicates.toArray(new Predicate[0]));

        };

        Pageable pageDetails = PageRequest.of(pageNumber, pageSize);

        Page<Performance> pageProducts = performanceRepository.findAll(specification, pageDetails);

        List<Performance> performanceList = pageProducts.getContent();

        int numberSeat = 0;

        for(Performance performance : performanceList ) {
            numberSeat = performanceSeatRepository.countSeatsByPerformanceIdAndStatus(performance.getPerformanceId(), PerformanceSeatStatus.AVAILABLE);

            performance.setAvailableSeats(numberSeat);

        }


        //List<Product> productList = productRepository.findAll( specification);

        List<PerformanceDTO> performanceDTOS = performanceList.stream()
                .map(performance -> {
                    PerformanceDTO dto = modelMapper.map(performance, PerformanceDTO.class);
                    dto.setCategoryName(performance.getShow().getCategory().getCategoryName());
                    dto.setImage(performance.getImage());
                    dto.setAvailableSeats(performance.getAvailableSeats());
                    return dto;
                })
                .toList();


        PerformanceResponse performanceResponse = new PerformanceResponse();
        performanceResponse.setContent(performanceDTOS);
        performanceResponse.setPageNumber(pageProducts.getNumber());
        performanceResponse.setPageSize(pageProducts.getSize());
        performanceResponse.setTotalElements(pageProducts.getTotalElements());
        performanceResponse.setTotalPages(pageProducts.getTotalPages());
        performanceResponse.setLastPage(pageProducts.isLast());
        return performanceResponse;

    }



    private String constructImageUrl(String imageName) {
        return imageBaseUrl.endsWith("/") ? imageBaseUrl + imageName : imageBaseUrl + "/" + imageName;
    }



    @Transactional
    @Override
    public PerformanceDTO updatePerformance(
            PerformanceDTO performanceDTO,
            Long performanceId) {

        Performance performanceFromDb = performanceRepository.findById(performanceId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Performance", "performanceId", performanceId
                ));

        // 1. Provjera trenutnog statusa izvedbe
        PerformanceStatus currentStatus = performanceFromDb.getStatus();

        if (currentStatus == PerformanceStatus.FINISHED
                || currentStatus == PerformanceStatus.SOLD_OUT) {

            throw new APIException(
                    "Završenu ili rasprodanu izvedbu nije moguće ažurirati."
            );
        }

        Performance performance = modelMapper.map(
                performanceDTO, Performance.class
        );

        // 2. Dohvat predstave
        Show show = performanceFromDb.getShow();

        if (performanceDTO.getShowId() != null) {
            show = showRepository.findById(performanceDTO.getShowId())
                    .orElseThrow(() -> new ResourceNotFoundException(
                            "Show", "showId", performanceDTO.getShowId()
                    ));
        }

        // 3. Provjera prodanih sjedala
        boolean hasSoldTickets =
                performanceSeatRepository
                        .existsByPerformance_PerformanceIdAndStatus(
                                performanceId,
                                PerformanceSeatStatus.SOLD
                        );

        // 4. Provjera privremeno zauzetih sjedala
        boolean hasHeldSeats =
                performanceSeatRepository
                        .existsByPerformance_PerformanceIdAndStatus(
                                performanceId,
                                PerformanceSeatStatus.HELD
                        );

        if (hasSoldTickets || hasHeldSeats) {
            throw new APIException(
                    "Izvedbu nije moguće ažurirati jer postoje prodane "
                            + "ulaznice ili privremeno zauzeta sjedala."
            );
        }

        // 5. Dohvat dvorane
        Hall currentHall = performanceFromDb.getHall();
        Hall newHall = currentHall;

        if (performanceDTO.getHallId() != null) {
            newHall = hallRepository.findById(performanceDTO.getHallId())
                    .orElseThrow(() -> new ResourceNotFoundException(
                            "Hall", "hallId", performanceDTO.getHallId()
                    ));
        }

        Long newHallId = newHall.getHallId();
        Long newShowId = show.getShowId();

        boolean hallChanged =
                !currentHall.getHallId().equals(newHallId);

        // 6. Promjena dvorane dopuštena samo u nacrtu
        if (hallChanged && currentStatus != PerformanceStatus.DRAFT) {
            throw new APIException(
                    "Dvoranu je moguće promijeniti samo ako je izvedba u nacrtu."
            );
        }

        // 7. Provjera vremena početka
        LocalDateTime newStart = performance.getLocalDateTime();

        if (!newStart.isAfter(LocalDateTime.now())) {
            throw new APIException(
                    "Vrijeme početka izvedbe mora biti u budućnosti."
            );
        }

        LocalDateTime newEnd = newStart.plusMinutes(show.getDuration());

        // 8. Provjera preklapanja termina u odabranoj dvorani
        List<Performance> overlapping =
                performanceRepository.findOverlappingPerformances(
                        newStart,
                        newEnd,
                        newHallId
                );

        overlapping.removeIf(p ->
                p.getPerformanceId().equals(performanceId)
        );

        if (!overlapping.isEmpty()) {

            String message = overlapping.stream()
                    .map(p -> "Izvedba: " + p.getShow().getShowName()
                            + ", početak: " + p.getLocalDateTime() + ", u dvorani: " + p.getHall().getName())
                    .collect(Collectors.joining(" | "));

            throw new APIException(
                    "Termin se preklapa s postojećim izvedbama: " + message
            );
        }

        // 9. Provjera novog statusa
        PerformanceStatus newStatus = performanceDTO.getStatus();

        if (newStatus == PerformanceStatus.FINISHED
                || newStatus == PerformanceStatus.SOLD_OUT) {

            throw new APIException(
                    "Status FINISHED ili SOLD_OUT nije moguće ručno postaviti."
            );
        }

        // 10. Izračun cijene s popustom
        double specialPrice = performanceDTO.getPrice()
                - ((performanceDTO.getDiscount() * 0.01)
                * performanceDTO.getPrice());

        specialPrice = BigDecimal.valueOf(specialPrice)
                .setScale(2, RoundingMode.HALF_UP)
                .doubleValue();

        // 11. Promjena dvorane i regeneriranje sjedala
        if (hallChanged) {

            List<Seat> newHallSeats =
                    seatRepository.findByHall_HallId(newHallId);

            if (newHallSeats.isEmpty()) {
                throw new APIException(
                        "Odabrana dvorana nema sjedala."
                );
            }

            // OVDJE dodati provjeru povezanih CartItem i OrderItem zapisa
            // prije brisanja postojećih sjedala.

            // Provjera povezanih narudžbi
            if (orderItemRepository
                    .existsByPerformanceSeat_Performance_PerformanceId(performanceId)) {

                throw new APIException(
                        "Dvoranu nije moguće promijeniti jer postoje povezane narudžbe."
                );
            }

            // Provjera povezanih košarica
            if (cartItemRepository
                    .existsByPerformanceSeat_Performance_PerformanceId(performanceId)) {

                throw new APIException(
                        "Dvoranu nije moguće promijeniti jer postoje sjedala u košaricama."
                );
            }

            // Obriši postojeće PerformanceSeat zapise
            entityManager.flush();

            performanceSeatRepository.deleteByPerformanceId(performanceId);

            // Ukloni stare entitete iz persistence contexta
            entityManager.clear();

            // Ponovno dohvati izvedbu
            performanceFromDb = performanceRepository.findById(performanceId)
                    .orElseThrow(() -> new ResourceNotFoundException(
                            "Performance", "performanceId", performanceId
                    ));

            // Ponovno dohvati povezane entitete nakon clear()
            newHall = hallRepository.findById(newHallId)
                    .orElseThrow(() -> new ResourceNotFoundException(
                            "Hall", "hallId", newHallId
                    ));

            show = showRepository.findById(newShowId)
                    .orElseThrow(() -> new ResourceNotFoundException(
                            "Show", "showId", newShowId
                    ));

            newHallSeats = seatRepository.findByHall_HallId(newHallId);

            // Postavi novu dvoranu
            performanceFromDb.setHall(newHall);

            // Ažuriraj kapacitet izvedbe
            performanceFromDb.setTotalSeats(newHallSeats.size());
            performanceFromDb.setAvailableSeats(newHallSeats.size());

            // Kreiraj nova sjedala
            List<PerformanceSeat> inventory = new ArrayList<>();

            for (Seat seat : newHallSeats) {

                PerformanceSeat ps = new PerformanceSeat();

                ps.setPerformance(performanceFromDb);
                ps.setSeat(seat);
                ps.setStatus(PerformanceSeatStatus.AVAILABLE);
                ps.setHeldUntil(null);
                ps.setHeldByCartId(null);
                ps.setPrice(specialPrice);

                inventory.add(ps);
            }

            performanceSeatRepository.saveAll(inventory);

            // Uskladi obje strane veze
            performanceFromDb.getPerformanceSeats().addAll(inventory);

        } else {

            // Dvorana nije promijenjena - ažuriraj samo cijene sjedala
            List<PerformanceSeat> availableSeats =
                    performanceSeatRepository
                            .findByPerformance_PerformanceIdAndStatus(
                                    performanceId,
                                    PerformanceSeatStatus.AVAILABLE
                            );

            for (PerformanceSeat seat : availableSeats) {
                seat.setPrice(specialPrice);
            }

            performanceSeatRepository.saveAll(availableSeats);
        }

        // 12. Ažuriranje osnovnih podataka izvedbe
        performanceFromDb.setShow(show);
        performanceFromDb.setDiscount(performance.getDiscount());
        performanceFromDb.setPrice(performance.getPrice());
        performanceFromDb.setSpecialPrice(specialPrice);
        performanceFromDb.setStatus(newStatus);
        performanceFromDb.setLocalDateTime(newStart);

        // 13. Spremanje izvedbe
        Performance savedPerformance =
                performanceRepository.save(performanceFromDb);

        PerformanceDTO dto = modelMapper.map(
                savedPerformance, PerformanceDTO.class
        );

        dto.setCategoryName(
                savedPerformance.getShow().getCategory().getCategoryName()
        );

        return dto;
    }


    @Override
    public PerformanceDTO patchedUpdatePerformance(Long performanceId, Map<String, Object> patchPayLoad) {

        Performance performanceFromDb = performanceRepository.findById(performanceId)
                .orElseThrow(()-> new ResourceNotFoundException("Performance", "performanceId", performanceId));

        // if exist product with same name
        String newPerformanceName = patchPayLoad.get("performanceName").toString();

//        if (newPerformanceName != null) {
//            Performance savedPerformanceByName = performanceRepository.findByPerformanceNameIgnoreCase(newPerformanceName);
//            if (savedPerformanceByName != null && !savedPerformanceByName.getPerformanceId().equals(performanceId)) {
//                throw new APIException("Performance with the name " + newPerformanceName + " already exists !");
//            }
//        }

        // if exists Id in JSON request body
        if(JsonPatchUtils.containsAnyIdKey(patchPayLoad)) {
            throw new APIException("Performance id not allowed in request body ");
        }

        Performance patchedPerformance = apply(patchPayLoad, performanceFromDb);

        Performance patchedSavedPerformance = performanceRepository.save(patchedPerformance);

        return modelMapper.map(patchedSavedPerformance, PerformanceDTO.class);
    }





    @Transactional
    @Override
    public PerformanceDTO deletePerformance(Long performanceId) {

        Performance performance = performanceRepository.findById(performanceId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Performance", "performanceId", performanceId));

        // Brisanje samo u DRAFT statusu
        if (performance.getStatus() != PerformanceStatus.DRAFT) {
            throw new APIException(
                    "Brisanje izvedbe dozvoljeno je samo u statusu DRAFT."
            );
        }

        // Provjera narudžbi
        if (orderItemRepository
                .existsByPerformanceSeat_Performance_PerformanceId(performanceId)) {
            throw new APIException(
                    "Izvedbu nije moguće obrisati jer postoje povezane narudžbe."
            );
        }

        // Provjera košarica
        if (cartItemRepository
                .existsByPerformanceSeat_Performance_PerformanceId(performanceId)) {
            throw new APIException(
                    "Izvedbu nije moguće obrisati jer postoje sjedala u košaricama."
            );
        }

        // Dohvat svih sjedala izvedbe
        List<PerformanceSeat> seats =
                performanceSeatRepository.findByPerformanceId(performanceId);



        // Provjera statusa sjedala
        boolean hasReservedOrSoldSeats = seats.stream()
                .anyMatch(seat ->
                        seat.getStatus() != PerformanceSeatStatus.AVAILABLE);

        if (hasReservedOrSoldSeats) {
            throw new APIException(
                    "Izvedbu nije moguće obrisati jer postoje rezervirana ili prodana sjedala."
            );
        }

        // Pripremi odgovor prije brisanja
        PerformanceDTO dto = modelMapper.map(performance, PerformanceDTO.class);


        int deletedSeats =
                performanceSeatRepository.deleteByPerformanceId(performanceId);

        entityManager.clear();

        Performance performanceToDelete = performanceRepository.findById(performanceId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Performance", "performanceId", performanceId));

        entityManager.remove(performanceToDelete);
        entityManager.flush();

        return dto;

    }






    @Override
    public PerformanceDTO updatePerformanceImage(Long performanceId, MultipartFile image) throws IOException {

        // Dohvati izvedbu iz baze
        Performance performanceFromDB = performanceRepository.findById(performanceId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Performance", "performanceId", performanceId
                ));

        // Spremi URL prethodne fotografije
        String oldImageUrl = performanceFromDB.getImage();

        // Učitaj novu fotografiju na Cloudinary
        String newImageUrl = fileService.uploadImage(path, image);

        Performance updatedPerformance;

        try {
            // Ažuriraj URL nove fotografije u bazi
            performanceFromDB.setImage(newImageUrl);

            // Spremi promjenu u bazu
            updatedPerformance = performanceRepository.saveAndFlush(performanceFromDB);

        } catch (RuntimeException ex) {

            // Ako spremanje u bazu ne uspije, obriši novoučitanu fotografiju
            try {
                fileService.deleteImage(newImageUrl);
            } catch (IOException cleanupException) {
                ex.addSuppressed(cleanupException);
            }

            throw ex;
        }

        // Nakon uspješnog spremanja obriši prethodnu fotografiju
        if (oldImageUrl != null && !oldImageUrl.isBlank()
                && !oldImageUrl.equals(newImageUrl)) {

            try {
                fileService.deleteImage(oldImageUrl);
            } catch (IOException ex) {
                // Nova fotografija je već spremljena.
                // Ne prekidamo zahtjev zbog neuspjelog čišćenja stare fotografije.
                // Ovdje je poželjno zabilježiti grešku loggerom.
            }
        }

        return modelMapper.map(updatedPerformance, PerformanceDTO.class);
    }


    @Override
    public void deletePerformanceImage(Long performanceId) throws IOException {

        Performance performance = performanceRepository.findById(performanceId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Performance", "performanceId", performanceId
                ));

        String imageUrl = performance.getImage();

        if (imageUrl == null || imageUrl.isBlank()) {
            throw new APIException("Izvedba nema spremljenu fotografiju.");
        }

        fileService.deleteImage(imageUrl);

        performance.setImage(null);
        performanceRepository.save(performance);
    }

    @Override
    @Transactional(readOnly = true)
    public PerformanceResponse getAllPerformances(
            Integer pageNumber,
            Integer pageSize,
            String sortBy,
            String sortDir,
            String name,
            Long hallId,
            PerformanceStatus status,
            LocalDate dateFrom,
            LocalDate dateTo
    ) {

        SortValidator.validateSort(sortBy, sortDir);

        // Provjera raspona datuma
        if (dateFrom != null
                && dateTo != null
                && dateFrom.isAfter(dateTo)) {

            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Početni datum ne može biti nakon završnog datuma."
            );
        }

        Specification<Performance> specification = (root, query, cb) -> {

            List<Predicate> predicates = new ArrayList<>();

            Join<Performance, Show> showJoin =
                    root.join("show");

            // Pretraživanje naziva predstave
            if (name != null && !name.isBlank()) {

                predicates.add(
                        cb.like(
                                cb.lower(showJoin.get("showName")),
                                "%" + name.trim()
                                        .toLowerCase(Locale.ROOT) + "%"
                        )
                );
            }

            // Filter prema dvorani
            if (hallId != null) {

                predicates.add(
                        cb.equal(
                                root.get("hall").get("hallId"),
                                hallId
                        )
                );
            }

            // Filter prema statusu izvedbe
            if (status != null) {

                predicates.add(
                        cb.equal(
                                root.get("status"),
                                status
                        )
                );
            }

            // Početni datum izvedbe
            if (dateFrom != null) {

                predicates.add(
                        cb.greaterThanOrEqualTo(
                                root.<LocalDateTime>get("localDateTime"),
                                dateFrom.atStartOfDay()
                        )
                );
            }

            // Završni datum izvedbe
            if (dateTo != null) {

                predicates.add(
                        cb.lessThan(
                                root.<LocalDateTime>get("localDateTime"),
                                dateTo.plusDays(1).atStartOfDay()
                        )
                );
            }

            // Postojeća logika sortiranja
            SortHelper.applySort(
                    query,
                    cb,
                    root,
                    sortBy,
                    sortDir
            );

            return cb.and(
                    predicates.toArray(new Predicate[0])
            );
        };

        // Paginacija
        Pageable pageDetails = PageRequest.of(
                pageNumber,
                pageSize
        );

        Page<Performance> pagePerformances =
                performanceRepository.findAll(
                        specification,
                        pageDetails
                );

        // Mapiranje izvedbi
        List<PerformanceDTO> performanceDTOs =
                pagePerformances.getContent()
                        .stream()
                        .map(performance -> {

                            PerformanceDTO dto = modelMapper.map(
                                    performance,
                                    PerformanceDTO.class
                            );

                            dto.setCategoryName(
                                    performance.getShow()
                                            .getCategory()
                                            .getCategoryName()
                            );

                            dto.setHallName(
                                    performance.getHall().getName()
                            );

                            dto.setImage(
                                    performance.getImage()
                            );

                            int availableSeats =
                                    performanceSeatRepository
                                            .countSeatsByPerformanceIdAndStatus(
                                                    performance.getPerformanceId(),
                                                    PerformanceSeatStatus.AVAILABLE
                                            );

                            dto.setAvailableSeats(availableSeats);

                            return dto;

                        })
                        .toList();

        // Priprema odgovora
        PerformanceResponse performanceResponse =
                new PerformanceResponse();

        performanceResponse.setContent(performanceDTOs);
        performanceResponse.setPageNumber(pagePerformances.getNumber());
        performanceResponse.setPageSize(pagePerformances.getSize());
        performanceResponse.setTotalElements(pagePerformances.getTotalElements());
        performanceResponse.setTotalPages(pagePerformances.getTotalPages());
        performanceResponse.setLastPage(pagePerformances.isLast());

        return performanceResponse;
    }

    //method for patch update
    public Performance apply(Map<String, Object> patchPayLoad, Performance tempPerformance) {

        ObjectNode performanceNode = objectMapper.convertValue(tempPerformance, ObjectNode.class);

        ObjectNode patchNode = objectMapper.convertValue(patchPayLoad, ObjectNode.class);

        performanceNode.setAll(patchNode);

        return objectMapper.convertValue(performanceNode, Performance.class);
    }



    @Override
    @Transactional(readOnly = true)
    public AdminPerformanceDetailsDTO getAdminPerformanceDetails(
            Long performanceId
    ) {

        // 1. Dohvaćanje izvedbe
        Performance performance = performanceRepository
                .findById(performanceId)
                .orElseThrow(() ->
                        new ResourceNotFoundException(
                                "Performance",
                                "performanceId",
                                performanceId
                        )
                );

        // 2. Ukupan kapacitet
        int totalSeats = performance.getTotalSeats();

        // 3. Broj prodanih ulaznica
        long soldTickets =
                orderItemRepository.countSoldTicketsByPerformanceId(
                        performanceId
                );

        // 4. Dostupna sjedala
        int availableSeats =
                performanceSeatRepository
                        .countSeatsByPerformanceIdAndStatus(
                                performanceId,
                                PerformanceSeatStatus.AVAILABLE
                        );

        // 5. Privremeno zauzeta sjedala
        int heldSeats =
                performanceSeatRepository
                        .countSeatsByPerformanceIdAndStatus(
                                performanceId,
                                PerformanceSeatStatus.HELD
                        );

        // 6. Ostvareni prihod
        Double revenue =
                orderItemRepository.getRevenueByPerformanceId(
                        performanceId
                );

        BigDecimal totalRevenue = BigDecimal.valueOf(
                revenue != null ? revenue : 0.0
        ).setScale(2, RoundingMode.HALF_UP);

        // 7. Izračun popunjenosti
        BigDecimal occupancyPercentage = totalSeats > 0
                ? BigDecimal.valueOf(soldTickets)
                .multiply(BigDecimal.valueOf(100))
                .divide(
                        BigDecimal.valueOf(totalSeats),
                        2,
                        RoundingMode.HALF_UP
                )
                : BigDecimal.ZERO.setScale(2);

        // 8. Priprema statističkih podataka
        PerformanceStatisticsDTO statistics =
                new PerformanceStatisticsDTO(
                        totalSeats,
                        soldTickets,
                        availableSeats,
                        heldSeats,
                        totalRevenue,
                        occupancyPercentage
                );

        // 9. Mapiranje osnovnih podataka izvedbe
        PerformanceDTO dto = new PerformanceDTO();

        dto.setPerformanceId(performance.getPerformanceId());

        dto.setShowId(performance.getShow().getShowId());
        dto.setShowName(performance.getShow().getShowName());
        dto.setShowDescription(
                performance.getShow().getShowDescription()
        );

        dto.setCategoryName(
                performance.getShow()
                        .getCategory()
                        .getCategoryName()
        );

        dto.setHallId(performance.getHall().getHallId());
        dto.setHallName(performance.getHall().getName());

        dto.setImage(performance.getImage());

        dto.setPrice(performance.getPrice());
        dto.setDiscount(performance.getDiscount());
        dto.setSpecialPrice(performance.getSpecialPrice());

        dto.setLocalDateTime(performance.getLocalDateTime());
        dto.setStatus(performance.getStatus());

        dto.setTotalSeats(totalSeats);
        dto.setAvailableSeats(availableSeats);

        // 10. Priprema konačnog odgovora
        return new AdminPerformanceDetailsDTO(
                dto,
                statistics,
                performance.getShow().getDuration()
        );
    }


    @Override
    @Transactional(readOnly = true)
    public PerformanceBuyerResponse getPerformanceBuyers(
            Long performanceId,
            Integer pageNumber,
            Integer pageSize,
            String search
    ) {

        // 1. Provjera postoji li izvedba
        if (!performanceRepository.existsById(performanceId)) {

            throw new ResourceNotFoundException(
                    "Performance",
                    "performanceId",
                    performanceId
            );
        }

        // 2. Priprema pretraživanja
        String searchTerm =
                search == null ? "" : search.trim();

        // 3. Paginacija
        Pageable pageable = PageRequest.of(
                pageNumber,
                pageSize
        );

        // 4. Dohvaćanje kupaca izvedbe
        Page<Object[]> pageBuyers =
                orderItemRepository.findPerformanceBuyers(
                        performanceId,
                        searchTerm,
                        pageable
                );

        // 5. Mapiranje rezultata
        List<PerformanceBuyerDTO> buyers =
                pageBuyers.getContent()
                        .stream()
                        .map(row -> new PerformanceBuyerDTO(

                                (String) row[0],

                                (String) row[1],

                                ((Number) row[2]).longValue(),

                                BigDecimal.valueOf(
                                        ((Number) row[3]).doubleValue()
                                ).setScale(
                                        2,
                                        RoundingMode.HALF_UP
                                )
                        ))
                        .toList();

        // 6. Priprema odgovora
        PerformanceBuyerResponse response =
                new PerformanceBuyerResponse();

        response.setContent(buyers);
        response.setPageNumber(pageBuyers.getNumber());
        response.setPageSize(pageBuyers.getSize());
        response.setTotalElements(pageBuyers.getTotalElements());
        response.setTotalPages(pageBuyers.getTotalPages());
        response.setLastPage(pageBuyers.isLast());

        return response;
    }

//    public Map<Long, Integer> getTotalReservedQuantities() {
//        //List<Object[]> rows = cartItemRepository.findTotalQuantities();
//
//        Map<Long, Integer> map = new HashMap<>();
//
//        for (Object[] row : rows) {
//            Long performanceId = (Long) row[0];
//            Integer total = ((Number) row[1]).intValue();
//            map.put(performanceId, total);
//        }
//
//        return map;
//    }
}




























