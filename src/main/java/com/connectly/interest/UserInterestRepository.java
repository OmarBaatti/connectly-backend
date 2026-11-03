package com.connectly.interest;

import com.connectly.chat.Category;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface UserInterestRepository extends JpaRepository<UserInterest, Long> {

    @Query("select ui.category from UserInterest ui where ui.user.id = :userId order by ui.category.name")
    List<Category> categoriesOf(@Param("userId") Long userId);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("delete from UserInterest ui where ui.user.id = :userId")
    void deleteAllOfUser(@Param("userId") Long userId);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("delete from UserInterest ui where ui.category.id = :categoryId")
    void deleteAllOfCategory(@Param("categoryId") Long categoryId);
}
