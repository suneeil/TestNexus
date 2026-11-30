package org.sun.testnexus.report;

import io.qameta.allure.Allure;
import io.qameta.allure.AllureLifecycle;
import io.qameta.allure.model.Attachment;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.util.UUID;

/** Adds attachments to either the current lifecycle item or an explicitly captured owner. */
public final class AllureAttachmentWriter {
    private static final String ATTACHMENT_SUFFIX = "-attachment.txt";

    private AllureAttachmentWriter() {
    }

    public static void attachText(String name, String body) {
        attachText(ReportContextRegistry.current().orElse(null), name, body);
    }

    public static void attachText(ReportContext context, String name, String body) {
        byte[] bytes = body == null ? new byte[0] : body.getBytes(StandardCharsets.UTF_8);
        AllureLifecycle lifecycle = Allure.getLifecycle();
        if(context == null) {
            if(lifecycle.getCurrentTestCaseOrStep().isEmpty()) {
                return;
            }
            lifecycle.addAttachment(name, "text/plain", ".txt", bytes);
            return;
        }

        String source = UUID.randomUUID() + ATTACHMENT_SUFFIX;
        Attachment attachment = new Attachment()
                .setName(name)
                .setType("text/plain")
                .setSource(source);

        if(context.ownerType() == ReportContext.OwnerType.FIXTURE) {
            lifecycle.updateFixture(context.allureUuid(), result -> {
                synchronized (result) {
                    result.getAttachments().add(attachment);
                }
            });
        } else {
            lifecycle.updateTestCase(context.allureUuid(), result -> {
                synchronized (result) {
                    result.getAttachments().add(attachment);
                }
            });
        }
        lifecycle.writeAttachment(source, new ByteArrayInputStream(bytes));
    }
}
