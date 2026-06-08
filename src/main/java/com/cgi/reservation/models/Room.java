package com.cgi.reservation.models;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * Per-room lock target.
 */
@Entity
@Table(name = "room")
@Getter
@NoArgsConstructor
@AllArgsConstructor
public class Room {

    @Id
    @Column(name = "room_number", nullable = false, updatable = false)
    private int roomNumber;
}
