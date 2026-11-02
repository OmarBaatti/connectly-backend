package com.connectly.seed;

import com.connectly.chat.*;
import com.connectly.geo.Country;
import com.connectly.geo.CountryRepository;
import com.connectly.geo.Region;
import com.connectly.geo.RegionRepository;
import com.connectly.user.User;
import com.connectly.user.UserRepository;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(properties = "app.seed.enabled=false")
@Transactional
class ChatModelPersistenceTest {

    @Autowired
    EntityManager em;
    @Autowired
    UserRepository userRepository;
    @Autowired
    CountryRepository countryRepository;
    @Autowired
    RegionRepository regionRepository;
    @Autowired
    ChatRoomRepository chatRoomRepository;
    @Autowired
    MessageRepository messageRepository;

    @Test
    void roomsAndMessagesAreLoadedPolymorphically() {
        Country italy = countryRepository.save(new Country("ZZ", "Testland", "Testlander", null, 1.0, 2.0));
        Region region = regionRepository.save(new Region("Test Region", italy));
        User alice = userRepository.save(new User("alice@test.dev", "alice", "hash", "Alice", "A"));
        User bob = userRepository.save(new User("bob@test.dev", "bob", "hash", "Bob", "B"));

        ChatRoom global = chatRoomRepository.save(new GlobalChatRoom("Global test"));
        ChatRoom countryRoom = chatRoomRepository.save(new CountryChatRoom(italy));
        ChatRoom regionRoom = chatRoomRepository.save(new RegionChatRoom(region));
        em.persist(new RoomMessage(alice, "hello room", countryRoom));
        Conversation conversation = new Conversation(alice, bob);
        em.persist(conversation);
        em.persist(new DirectMessage(bob, "hello alice", conversation));
        em.flush();
        em.clear();

        List<ChatRoom> rooms = chatRoomRepository.findAll();
        assertThat(rooms).extracting(Object::getClass)
                .contains(GlobalChatRoom.class, CountryChatRoom.class, RegionChatRoom.class);
        assertThat(global.getId()).isNotNull();
        assertThat(regionRoom.getName()).isEqualTo("Test Region");

        List<Message> messages = messageRepository.findAll();
        assertThat(messages).extracting(Object::getClass)
                .containsExactlyInAnyOrder(RoomMessage.class, DirectMessage.class);
    }
}
