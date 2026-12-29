package com.artcenter.trust.infrastructure;

import com.artcenter.common.ports.ReportTargetExistencePort;
import com.artcenter.trust.application.ReportTargetValidator;
import com.artcenter.trust.domain.ReportTargetType;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

@Component
public class JpaReportTargetValidator implements ReportTargetValidator {

    private final Map<String, ReportTargetExistencePort> existencePorts;
    private final TransactionReviewRepository transactionReviewRepository;

    public JpaReportTargetValidator(
            List<ReportTargetExistencePort> existencePorts,
            TransactionReviewRepository transactionReviewRepository
    ) {
        this.existencePorts = existencePorts.stream()
                .collect(Collectors.toMap(
                        ReportTargetExistencePort::supportedTargetType,
                        Function.identity()
                ));
        this.transactionReviewRepository = transactionReviewRepository;
    }

    @Override
    public boolean exists(ReportTargetType targetType, UUID targetId) {
        if (targetType == null || targetId == null) {
            return false;
        }
        if (targetType == ReportTargetType.REVIEW) {
            return transactionReviewRepository.existsById(targetId);
        }
        ReportTargetExistencePort port = existencePorts.get(targetType.name());
        return port != null && port.exists(targetId);
    }
}
