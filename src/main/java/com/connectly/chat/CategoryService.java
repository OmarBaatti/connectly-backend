package com.connectly.chat;

import com.connectly.common.AuditLog;
import com.connectly.common.ConflictException;
import com.connectly.common.NotFoundException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Interest categories. A category and its global chat room always come as a pair: creating one
 * creates the other, renaming keeps their names in step, and deleting needs the room to be
 * empty so no conversation is lost.
 */
@Service
@RequiredArgsConstructor
public class CategoryService {

    private final CategoryRepository categoryRepository;
    private final InterestChatRoomRepository roomRepository;
    private final RoomMessageRepository messageRepository;

    @Transactional(readOnly = true)
    public List<CategoryResponse> list() {
        Map<Long, Long> roomByCategory = roomRepository.findAllGlobal().stream()
                .collect(Collectors.toMap(room -> room.getCategory().getId(), InterestChatRoom::getId));
        return categoryRepository.findAll().stream()
                .sorted(java.util.Comparator.comparing(Category::getName, String.CASE_INSENSITIVE_ORDER))
                .map(c -> new CategoryResponse(c.getId(), c.getName(), c.getDescription(), roomByCategory.get(c.getId())))
                .toList();
    }

    @Transactional
    public CategoryResponse create(String name, String description) {
        String trimmed = name.trim();
        if (categoryRepository.existsByNameIgnoreCase(trimmed)) {
            throw new ConflictException("A category with this name already exists");
        }
        Category category = categoryRepository.save(new Category(trimmed, clean(description)));
        InterestChatRoom room = roomRepository.save(new InterestChatRoom(category, null));
        AuditLog.info("CATEGORY_CREATED", "category", category.getId());
        return toResponse(category, room);
    }

    @Transactional
    public CategoryResponse update(Long id, String name, String description) {
        Category category = find(id);
        String trimmed = name.trim();
        if (categoryRepository.existsByNameIgnoreCaseAndIdNot(trimmed, id)) {
            throw new ConflictException("A category with this name already exists");
        }
        category.setName(trimmed);
        category.setDescription(clean(description));
        InterestChatRoom global = null;
        for (InterestChatRoom room : roomRepository.findByCategory(category)) {
            room.setName(room.getCountry() == null ? trimmed : trimmed + " - " + room.getCountry().getName());
            if (room.getCountry() == null) {
                global = room;
            }
        }
        return toResponse(category, global);
    }

    @Transactional
    public void delete(Long id) {
        Category category = find(id);
        List<InterestChatRoom> rooms = roomRepository.findByCategory(category);
        if (!rooms.isEmpty() && messageRepository.existsByRoomIdIn(rooms.stream().map(InterestChatRoom::getId).toList())) {
            throw new ConflictException("This category's chat has messages and cannot be deleted");
        }
        AuditLog.info("CATEGORY_DELETED", "category", id);
        roomRepository.deleteAll(rooms);
        categoryRepository.delete(category);
    }

    private Category find(Long id) {
        return categoryRepository.findById(id).orElseThrow(() -> new NotFoundException("Category not found"));
    }

    private CategoryResponse toResponse(Category category, InterestChatRoom room) {
        return new CategoryResponse(category.getId(), category.getName(), category.getDescription(),
                room == null ? null : room.getId());
    }

    private String clean(String text) {
        return text == null || text.isBlank() ? null : text.trim();
    }
}
