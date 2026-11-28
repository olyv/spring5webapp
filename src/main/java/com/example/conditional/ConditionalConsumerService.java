package com.example.conditional;

import com.example.conditional.ConditionalConfiguration.ExpressionFeatureService;
import com.example.conditional.ConditionalConfiguration.MagicFlagService;
import com.example.conditional.ConditionalConfiguration.WebOnlyWorker;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Optional;

@Service
public class ConditionalConsumerService {

    final StorageClient primaryStorage;
    final StorageClient s3Storage;
    final List<Notifier> notifiers;
    final Optional<ExpressionFeatureService> expressionFeatureService;
    final ObjectProvider<MagicFlagService> magicFlagService;

    @Autowired(required = false)
    WebOnlyWorker webOnlyWorker;

    public ConditionalConsumerService(
            StorageClient primaryStorage,
            @Qualifier("s3StorageClient") StorageClient s3Storage,
            List<Notifier> notifiers,
            Optional<ExpressionFeatureService> expressionFeatureService,
            ObjectProvider<MagicFlagService> magicFlagService) {
        this.primaryStorage = primaryStorage;
        this.s3Storage = s3Storage;
        this.notifiers = notifiers;
        this.expressionFeatureService = expressionFeatureService;
        this.magicFlagService = magicFlagService;
    }
}
