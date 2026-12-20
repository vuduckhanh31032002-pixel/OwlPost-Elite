package edu.khanh2002.chatapp.repository;

import edu.khanh2002.chatapp.entity.ChatRoom;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface ChatRoomRepository extends JpaRepository<ChatRoom, Long> {

    @Query("SELECT rm.room FROM RoomMember rm WHERE rm.id.userId = :user1Id AND rm.deleted = false " +
           "AND rm.room.isPrivate = true " +
           "AND EXISTS (SELECT rm2 FROM RoomMember rm2 WHERE rm2.room = rm.room AND rm2.id.userId = :user2Id) " +
           "ORDER BY rm.room.id DESC")
    List<ChatRoom> findActivePrivateRooms(@Param("user1Id") Long user1Id, @Param("user2Id") Long user2Id);

    /** Có thể có hơn 1 phòng riêng giữa 2 người (tạo trùng): lấy phòng mới nhất thay vì báo lỗi 500. */
    default Optional<ChatRoom> findActivePrivateRoom(Long user1Id, Long user2Id) {
        return findActivePrivateRooms(user1Id, user2Id).stream().findFirst();
    }

    @Query("SELECT rm.room FROM RoomMember rm WHERE rm.id.userId = :user1Id " +
           "AND rm.room.isPrivate = true " +
           "AND rm.room.id <> :excludeRoomId " +
           "AND EXISTS (SELECT rm2 FROM RoomMember rm2 WHERE rm2.room = rm.room AND rm2.id.userId = :user2Id)")
    List<ChatRoom> findOtherPrivateRoomsBetween(@Param("user1Id") Long user1Id,
                                                @Param("user2Id") Long user2Id,
                                                @Param("excludeRoomId") Long excludeRoomId);
}