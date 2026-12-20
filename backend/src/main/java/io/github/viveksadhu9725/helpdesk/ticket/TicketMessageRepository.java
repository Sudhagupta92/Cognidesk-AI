package io.github.viveksadhu9725.helpdesk.ticket;

import java.util.List;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

public interface TicketMessageRepository extends JpaRepository<TicketMessage, Long> {

	@EntityGraph(attributePaths = "sender")
	List<TicketMessage> findByTicketIdOrderByCreatedAtAsc(Long ticketId);

}
