package io.github.olgastarikova.ateliershop.service.impl;

import io.github.olgastarikova.ateliershop.dto.size.SizeAdminDto;
import io.github.olgastarikova.ateliershop.dto.size.SizeDto;
import io.github.olgastarikova.ateliershop.dto.size.SizeRequestDto;
import io.github.olgastarikova.ateliershop.exception.ConflictException;
import io.github.olgastarikova.ateliershop.exception.ConstraintViolations;
import io.github.olgastarikova.ateliershop.exception.EntityNotFoundException;
import io.github.olgastarikova.ateliershop.mapper.SizeMapper;
import io.github.olgastarikova.ateliershop.model.Size;
import io.github.olgastarikova.ateliershop.repository.ProductVariantRepository;
import io.github.olgastarikova.ateliershop.repository.SizeRepository;
import io.github.olgastarikova.ateliershop.service.SizeService;
import java.util.Comparator;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class SizeServiceImpl implements SizeService {

    /** One rule for every list of sizes. */
    static final Comparator<Size> DISPLAY_ORDER =
            Comparator.comparingInt(Size::getSortOrder).thenComparing(Size::getCode);

    private final SizeRepository sizeRepository;
    private final ProductVariantRepository variantRepository;
    private final SizeMapper sizeMapper;

    @Override
    @Transactional(readOnly = true)
    public List<SizeDto> getAll() {
        return sizeRepository.findAll().stream()
                .sorted(DISPLAY_ORDER)
                .map(sizeMapper::toDto)
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public SizeAdminDto getForAdmin(Long id) {
        return sizeMapper.toAdminDto(findOrThrow(id));
    }

    @Override
    @Transactional
    public SizeAdminDto create(SizeRequestDto request) {
        if (sizeRepository.existsByCode(request.code())) {
            throw codeTaken(request.code());
        }
        Size size = new Size();
        size.setCode(request.code());
        apply(size, request);
        saveAndFlush(size);
        return sizeMapper.toAdminDto(size);
    }

    @Override
    @Transactional
    public SizeAdminDto update(Long id, SizeRequestDto request) {
        Size size = findOrThrow(id);
        if (!size.getCode().equals(request.code())) {
            throw new ConflictException("The code of an existing size cannot be changed"
                    + " (current code: " + size.getCode() + ")");
        }
        apply(size, request);
        return sizeMapper.toAdminDto(size);
    }

    @Override
    @Transactional
    public void delete(Long id) {
        Size size = sizeRepository.findByIdForUpdate(id).orElseThrow(() -> notFound(id));
        if (variantRepository.existsBySizeId(id)) {
            throw new ConflictException("The size is used in product variants and cannot be"
                    + " deleted: " + size.getCode());
        }
        size.setDeleted(true);
    }

    private Size findOrThrow(Long id) {
        return sizeRepository.findById(id)
                .orElseThrow(() -> notFound(id));
    }

    private static EntityNotFoundException notFound(Long id) {
        return new EntityNotFoundException("Size not found: " + id);
    }

    private static void apply(Size size, SizeRequestDto request) {
        size.setSortOrder(request.sortOrder());
    }

    private void saveAndFlush(Size size) {
        try {
            sizeRepository.saveAndFlush(size);
        } catch (DataIntegrityViolationException e) {
            // the same code saved at the same moment by another request: ux_sizes_code wins;
            // any other violation is a real error, not a taken code
            if (ConstraintViolations.isViolated(e, "ux_sizes_code")) {
                throw codeTaken(size.getCode());
            }
            throw e;
        }
    }

    private static ConflictException codeTaken(String code) {
        return new ConflictException("Code is already used by another size: " + code);
    }
}
