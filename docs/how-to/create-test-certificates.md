# Create certificates for tests

Use this procedure to try Modbus/TCP Security. Do not use these certificates in a plant.

You need the `keytool` command of the JDK. Replace `changeit` with your own password.

1. Create a certificate authority.

   ```
   keytool -genkeypair -alias ca -keyalg EC -groupname secp256r1 -dname CN=test-ca -ext bc:c=ca:true \
       -keystore ca.p12 -storepass changeit
   keytool -exportcert -alias ca -keystore ca.p12 -storepass changeit -file ca.cer
   ```

2. Create the key of the client and a signing request.

   ```
   keytool -genkeypair -alias key -keyalg EC -groupname secp256r1 -dname CN=operator \
       -keystore client.p12 -storepass changeit
   keytool -certreq -alias key -keystore client.p12 -storepass changeit -file client.csr
   ```

3. Sign the request with a role. The value is the DER form of the string: `0c`, the length, then the bytes.
   This example gives the role `Operator`.

   ```
   keytool -gencert -alias ca -keystore ca.p12 -storepass changeit -infile client.csr -outfile client.cer \
       -ext 1.3.6.1.4.1.50316.802.1=0c084f70657261746f72
   ```

4. Import the authority, then the signed certificate.

   ```
   keytool -importcert -alias ca -keystore client.p12 -storepass changeit -file ca.cer -noprompt
   keytool -importcert -alias key -keystore client.p12 -storepass changeit -file client.cer
   ```

5. Do steps 2 to 4 for the server. In step 3, give the address instead of a role:
   `-ext SAN=ip:127.0.0.1,dns:localhost`.

6. Create a trust store that holds the authority.

   ```
   keytool -importcert -alias ca -keystore trust.p12 -storepass changeit -file ca.cer -noprompt
   ```

For the meaning of the settings, read the [TLS reference](../reference/tls.md).
