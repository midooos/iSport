package com.isport.repository;

import java.time.LocalDateTime;
import java.util.List;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import com.isport.entity.Event;

// Les regroupements utilisent les inscriptions actuelles, y compris les événements passés.
public interface ActivityRepository extends Repository<Event, Long> {
    interface SportCount {
        String getSport();
        long getTotal();
        long getCompleted();
    }

    interface MonthCount {
        int getYearNumber();
        int getMonthNumber();
        long getTotal();
    }

    long countByOrganizer_Id(Long id);

    @Query("""
        select e.sportKey as sport, count(e) as total,
               sum(case when e.startsAt <= :now then 1 else 0 end) as completed
        from Event e join e.participants p
        where p.id = :userId and e.startsAt >= :start and e.startsAt < :end
        group by e.sportKey order by count(e) desc, e.sportKey
        """)
    List<SportCount> registrations(Long userId, LocalDateTime start, LocalDateTime end, LocalDateTime now);

    @Query("""
        select e.sportKey as sport, count(e) as total,
               sum(case when e.startsAt <= :now then 1 else 0 end) as completed
        from Event e
        where e.organizer.id = :userId and e.startsAt >= :start and e.startsAt < :end
        group by e.sportKey order by count(e) desc, e.sportKey
        """)
    List<SportCount> organized(Long userId, LocalDateTime start, LocalDateTime end, LocalDateTime now);

    @Query("""
        select e.sportKey as sport, count(e) as total,
               sum(case when e.startsAt < :now then 1 else 0 end) as completed
        from Event e join e.participants p
        where p.id = :userId
        group by e.sportKey order by count(e) desc, e.sportKey
        """)
    List<SportCount> bySport(Long userId, LocalDateTime now);

    @Query("""
        select year(e.startsAt) as yearNumber, month(e.startsAt) as monthNumber, count(e) as total
        from Event e join e.participants p where p.id = :userId
        group by year(e.startsAt), month(e.startsAt)
        order by year(e.startsAt), month(e.startsAt)
        """)
    List<MonthCount> byMonth(Long userId);

    @Query(EventRepository.UPCOMING_SUMMARY + """
        where e.startsAt > :now and size(e.participants) < e.maxParticipants
        and not exists (select 1 from Event other join other.participants p
                        where other.id = e.id and p.id = :userId)
        order by e.startsAt, e.id
        """)
    List<EventSummary> available(Long userId, LocalDateTime now);
}
