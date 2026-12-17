package com.bookclub.game.book.library.db;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import java.util.List;

interface PopularLoanRepository extends JpaRepository<PopularLoanRow, Long> {

    List<PopularLoanRow> findByPeriodAndKdcAndPageNoOrderBySeq(String period, String kdc, int pageNo);

    @Modifying
    @Query("delete from PopularLoanRow r where r.period = :period and r.kdc = :kdc")
    void deleteGroup(String period, String kdc);
}
