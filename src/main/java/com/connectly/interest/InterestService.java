package com.connectly.interest;

import com.connectly.chat.Category;
import com.connectly.chat.CategoryRepository;
import com.connectly.common.BadRequestException;
import com.connectly.common.NotFoundException;
import com.connectly.user.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.LinkedHashSet;
import java.util.List;

@Service
@RequiredArgsConstructor
public class InterestService {

    /** Enough to describe someone; more would make "shares an interest" meaningless. */
    public static final int MAX_INTERESTS = 10;

    private final UserInterestRepository interests;
    private final CategoryRepository categories;
    private final UserRepository users;

    @Transactional(readOnly = true)
    public List<InterestResponse> of(Long userId) {
        return interests.categoriesOf(userId).stream().map(InterestResponse::from).toList();
    }

    /** Replaces the person's interests with exactly these subjects. */
    @Transactional
    public List<InterestResponse> replace(Long userId, List<Long> categoryIds) {
        var wanted = new LinkedHashSet<>(categoryIds);
        if (wanted.size() > MAX_INTERESTS) {
            throw new BadRequestException("Choose at most " + MAX_INTERESTS + " interests");
        }
        List<Category> found = categories.findAllById(wanted);
        if (found.size() != wanted.size()) {
            throw new BadRequestException("One of the subjects does not exist");
        }
        var user = users.findById(userId).orElseThrow(() -> new NotFoundException("User not found"));
        interests.deleteAllOfUser(userId);
        interests.flush();
        interests.saveAll(found.stream().map(category -> new UserInterest(user, category)).toList());
        return found.stream().sorted(java.util.Comparator.comparing(Category::getName)).map(InterestResponse::from).toList();
    }
}
