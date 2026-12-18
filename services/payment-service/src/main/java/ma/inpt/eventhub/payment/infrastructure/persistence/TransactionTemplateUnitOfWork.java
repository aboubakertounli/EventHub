package ma.inpt.eventhub.payment.infrastructure.persistence;

import java.util.function.Supplier;

import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import ma.inpt.eventhub.payment.application.port.out.UnitOfWork;

@Component
public class TransactionTemplateUnitOfWork implements UnitOfWork {

    private final TransactionTemplate template;

    public TransactionTemplateUnitOfWork(PlatformTransactionManager transactionManager) {
        this.template = new TransactionTemplate(transactionManager);
    }

    @Override
    public <T> T execute(Supplier<T> work) {
        return template.execute(status -> work.get());
    }
}