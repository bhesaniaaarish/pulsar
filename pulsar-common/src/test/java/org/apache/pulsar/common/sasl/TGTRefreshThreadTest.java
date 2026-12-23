/*
 * Licensed to the Apache Software Foundation (ASF) under one
 * or more contributor license agreements.  See the NOTICE file
 * distributed with this work for additional information
 * regarding copyright ownership.  The ASF licenses this file
 * to you under the Apache License, Version 2.0 (the
 * "License"); you may not use this file except in compliance
 * with the License.  You may obtain a copy of the License at
 *
 *   http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing,
 * software distributed under the License is distributed on an
 * "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY
 * KIND, either express or implied.  See the License for the
 * specific language governing permissions and limitations
 * under the License.
 */
package org.apache.pulsar.common.sasl;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.testng.Assert.assertEquals;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Date;
import java.util.Map;
import javax.security.auth.Subject;
import javax.security.auth.kerberos.KerberosPrincipal;
import javax.security.auth.kerberos.KerberosTicket;
import org.awaitility.Awaitility;
import org.testng.annotations.Test;

public class TGTRefreshThreadTest {

    @Test
    public void testTicketCacheRefreshRunsKinitCommand() throws Exception {
        Path output = Files.createTempFile("kinit", ".out");
        try {
            // a TGT that is about to expire, so that the thread refreshes it immediately
            long now = System.currentTimeMillis();
            KerberosPrincipal client = new KerberosPrincipal("client@EXAMPLE.COM");
            KerberosPrincipal server = new KerberosPrincipal("krbtgt/EXAMPLE.COM@EXAMPLE.COM");
            KerberosTicket tgt = new KerberosTicket(new byte[1], client, server, new byte[1], 1,
                    new boolean[0], new Date(now), new Date(now), new Date(now + 30_000),
                    new Date(now + 3_600_000), null);
            Subject subject = new Subject();
            subject.getPrivateCredentials().add(tgt);

            JAASCredentialsContainer container = mock(JAASCredentialsContainer.class);
            when(container.getSubject()).thenReturn(subject);
            when(container.isUsingTicketCache()).thenReturn(true);
            // the refresh arguments are appended to the command, so this writes them to the output file
            when(container.getConfiguration())
                    .thenReturn(Map.of(SaslConstants.KINIT_COMMAND, "echo > '" + output + "'"));

            TGTRefreshThread thread = new TGTRefreshThread(container);
            thread.start();
            try {
                Awaitility.await().untilAsserted(() -> assertEquals(Files.readString(output).trim(), "-R"));
            } finally {
                thread.interrupt();
                thread.join(10_000);
            }
        } finally {
            Files.deleteIfExists(output);
        }
    }
}
