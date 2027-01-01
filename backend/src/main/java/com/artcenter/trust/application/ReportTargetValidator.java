package com.artcenter.trust.application;

import com.artcenter.trust.domain.ReportTargetType;

import java.util.UUID;

public interface ReportTargetValidator {
    boolean exists(ReportTargetType targetType, UUID targetId);
}