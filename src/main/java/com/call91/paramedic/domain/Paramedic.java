package com.call91.paramedic.domain;

import com.call91.global.common.BaseTimeEntity;
import com.call91.team.domain.Team;
import jakarta.persistence.*;

@Entity
@Table(name = "paramedic")
public class Paramedic extends BaseTimeEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "team_id", nullable = false)
    private Team team;

    @Column(nullable = false, length = 100)
    private String name;

    protected Paramedic() {
    }

    public Paramedic(Team team, String name) {
        this.team = team;
        this.name = name;
    }

    public Long getId() {
        return id;
    }

    public Team getTeam() {
        return team;
    }

    public String getName() {
        return name;
    }

    public void updateName(String name) {
        this.name = name;
    }

    public void changeTeam(Team team) {
        this.team = team;
    }
}
