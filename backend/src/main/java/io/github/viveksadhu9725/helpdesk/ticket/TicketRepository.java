package io.github.viveksadhu9725.helpdesk.ticket;

import java.util.Optional;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;

public interface TicketRepository extends JpaRepository<Ticket, Long>, JpaSpecificationExecutor<Ticket> {

	@Override
	@EntityGraph(attributePaths = { "category", "customer", "assignedAgent" })
	Page<Ticket> findAll(Specification<Ticket> spec, Pageable pageable);

	@EntityGraph(attributePaths = { "category", "customer", "assignedAgent" })
	Optional<Ticket> findWithDetailsById(Long id);

	boolean existsByCategoryId(Long categoryId);

	@Query(value = "SELECT nextval('ticket_number_seq')", nativeQuery = true)
	long nextTicketSequenceValue();

}
