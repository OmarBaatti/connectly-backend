package com.connectly.chat;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;

public interface InterestChatRoomRepository extends JpaRepository<InterestChatRoom, Long> {

    boolean existsByCategoryAndCountryIsNull(Category category);

    /** Every room of the category: the global one and any per-country ones. */
    List<InterestChatRoom> findByCategory(Category category);

    @Query("select ir from InterestChatRoom ir join fetch ir.category where ir.country is null")
    List<InterestChatRoom> findAllGlobal();
}
