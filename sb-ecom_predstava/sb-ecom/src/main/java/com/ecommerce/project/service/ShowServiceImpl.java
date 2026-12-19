package com.ecommerce.project.service;

import com.ecommerce.project.exception.APIException;
import com.ecommerce.project.exception.ResourceNotFoundException;
import com.ecommerce.project.helper.SortValidator;
import com.ecommerce.project.model.Category;
import com.ecommerce.project.model.Performance;
import com.ecommerce.project.model.Show;
import com.ecommerce.project.payload.ShowDTO;
import com.ecommerce.project.payload.ShowResponse;
import com.ecommerce.project.repositories.CategoryRepository;
import com.ecommerce.project.repositories.PerformanceRepository;
import com.ecommerce.project.repositories.ShowRepository;
import org.modelmapper.ModelMapper;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Objects;

@Service
public class ShowServiceImpl implements ShowService{

    @Autowired
    private PerformanceRepository performanceRepository;

    @Autowired
    private ShowRepository showRepository;

    @Autowired
    private CategoryRepository categoryRepository;

    @Autowired
    private ModelMapper modelMapper;

    @Override
    public ShowDTO createShow(ShowDTO showDTO, Long categoryId) {

        Show show = modelMapper.map(showDTO, Show.class);

        Category category = categoryRepository.findById(categoryId)
                .orElseThrow(() ->
                        new ResourceNotFoundException("Category", "categoryId", categoryId));

        Show showFromDb = showRepository.findByShowNameIgnoreCase(show.getShowName());

        if (showFromDb != null) {
            throw new APIException("Predstava s imenom " + showDTO.getShowName() + " već postoji.");
        }

        if (show.getDuration() == null || show.getDuration() <= 0) {
            throw new APIException("Trajanje predstave mora biti veće od 0 minuta.");
        }

        if(show.getShowDescription().trim().length() < 100 || show.getShowDescription().trim().length() > 1000) {
            throw new APIException("Opis mora imati između 100 i 1000 znakova..");
        }

        show.setCategory(category);
        Show savedShow = showRepository.save(show);

        return modelMapper.map(savedShow, ShowDTO.class);
    }



    @Override
    public ShowResponse getAllShow(Integer pageNumber, Integer pageSize, String sortBy, String sortOrder) {

        SortValidator.validateSort(sortBy, sortOrder);

        Sort sortByAndOrder = sortOrder.equalsIgnoreCase("asc")
                ? Sort.by(sortBy).ascending()
                : Sort.by(sortBy).descending();
        Pageable padeDetails = PageRequest.of(pageNumber, pageSize, sortByAndOrder);
        Page<Show> showPage = showRepository.findAll(padeDetails);

        List<Show> showList = showPage.getContent();

//        if (showList.isEmpty()) {
//            throw new APIException("\"No show created till now.\"");
//        }

        List<ShowDTO> showDTOList= showList.stream()
                .map(show -> {
                    ShowDTO dto = modelMapper.map(show, ShowDTO.class);
//                    dto.setCategoryName(
//                            show.getCategory().getCategoryName()
//                    );
                    return dto;
                }).toList();

        ShowResponse showResponse = new ShowResponse();
        showResponse.setContent(showDTOList);
        showResponse.setPageNumber(showPage.getNumber());
        showResponse.setPageSize(showPage.getSize());
        showResponse.setTotalElements(showPage.getTotalElements());
        showResponse.setTotalPages(showPage.getTotalPages());
        showResponse.setLastPage(showPage.isLast());

        return showResponse;
    }

    @Override
    public List<ShowDTO> getAllShowsWithoutPagination() {

        List<Show> shows = showRepository.findAll(
                Sort.by("showName").ascending()
        );

        return shows.stream()
                .map(show -> modelMapper.map(show, ShowDTO.class))
                .toList();
    }

    @Transactional
    @Override
    public ShowDTO deleteShow(Long showId) {

        Show show = showRepository.findById(showId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Show", "showId", showId));

        if (performanceRepository.existsByShow_ShowId(showId)) {
            throw new APIException(
                    "Predstavu nije moguće obrisati jer ima povezane izvedbe."
            );
        }

        ShowDTO dto = modelMapper.map(show, ShowDTO.class);

        showRepository.delete(show);
        showRepository.flush();

        return dto;
    }



    @Transactional
    @Override
    public ShowDTO updateShow(
            ShowDTO showDTO,
            Long showId,
            Long categoryId
    ) {
        Show showFromDb = showRepository.findById(showId)
                .orElseThrow(() ->
                        new ResourceNotFoundException(
                                "Show", "showId", showId
                        ));

        Category category = categoryRepository.findById(categoryId)
                .orElseThrow(() ->
                        new ResourceNotFoundException(
                                "Category", "categoryId", categoryId
                        ));

        Show show = modelMapper.map(showDTO, Show.class);

        Show savedShowByName =
                showRepository.findByShowNameIgnoreCase(
                        show.getShowName()
                );

        // Provjera naziva predstave
        if (savedShowByName != null) {
            if (!savedShowByName.getShowId().equals(showId)) {
                throw new APIException(
                        "Predstava s imenom " +
                                show.getShowName() +
                                " već postoji!"
                );
            }
        }

        // Provjera trajanja
        if (show.getDuration() == null || show.getDuration() <= 0) {
            throw new APIException(
                    "Trajanje predstave mora biti veće od 0 minuta."
            );
        }

        // Provjera opisa
        if (show.getShowDescription().trim().length() < 100 ||
                show.getShowDescription().trim().length() > 1000) {

            throw new APIException(
                    "Opis mora imati između 100 i 1000 znakova."
            );
        }

        // Provjera kolizije samo ako se trajanje mijenja
        if (!Objects.equals(
                showFromDb.getDuration(),
                show.getDuration()
        )) {
            validateDurationChange(
                    showId,
                    show.getDuration()
            );
        }

        // Ažuriranje predstave nakon uspješnih provjera
        showFromDb.setShowName(show.getShowName());
        showFromDb.setDuration(show.getDuration());
        showFromDb.setShowDescription(show.getShowDescription());
        showFromDb.setCategory(category);

        Show updatedShow = showRepository.save(showFromDb);

        return modelMapper.map(updatedShow, ShowDTO.class);
    }




    private void validateDurationChange(Long showId, long newDuration) {

        LocalDateTime now = LocalDateTime.now();

        DateTimeFormatter formatter =
                DateTimeFormatter.ofPattern("dd.MM.yyyy. HH:mm");

        List<Performance> performances =
                performanceRepository.findByShow_ShowId(showId);

        for (Performance performance : performances) {

            LocalDateTime newStart = performance.getLocalDateTime();

            LocalDateTime newEnd =
                    newStart.plusMinutes(newDuration);

            // Preskačemo izvedbe čiji je novi termin u cijelosti prošao
            if (!newEnd.isAfter(now)) {
                continue;
            }

            Long hallId = performance.getHall().getHallId();

            List<Performance> possibleOverlaps =
                    performanceRepository
                            .findByHall_HallIdAndLocalDateTimeBefore(
                                    hallId,
                                    newEnd
                            );

            for (Performance other : possibleOverlaps) {

                // Izvedba se ne uspoređuje sama sa sobom
                if (Objects.equals(
                        performance.getPerformanceId(),
                        other.getPerformanceId()
                )) {
                    continue;
                }

                // Ako je riječ o istoj predstavi,
                // i druga izvedba dobiva novo trajanje
                long otherDuration =
                        Objects.equals(
                                other.getShow().getShowId(),
                                showId
                        )
                                ? newDuration
                                : other.getShow().getDuration();

                LocalDateTime otherStart =
                        other.getLocalDateTime();

                LocalDateTime otherEnd =
                        otherStart.plusMinutes(otherDuration);

                // Zanemarujemo kolizije koje su u cijelosti u prošlosti
                if (!otherEnd.isAfter(now)) {
                    continue;
                }

                boolean overlaps =
                        newStart.isBefore(otherEnd) &&
                                otherStart.isBefore(newEnd);

                if (overlaps) {
                    throw new APIException(
                            "Trajanje predstave nije moguće promijeniti " +
                                    "jer bi došlo do preklapanja termina. " +
                                    "Izvedba: " +
                                    performance.getShow().getShowName() +
                                    ", početak: " +
                                    newStart.format(formatter) +
                                    ", preklapa se s izvedbom: " +
                                    other.getShow().getShowName() +
                                    ", početak: " +
                                    otherStart.format(formatter) +
                                    ", dvorana: " +
                                    performance.getHall().getName() + "."
                    );
                }
            }
        }
    }
}





































