import { createApp } from "./app.js";
import { loadConfig } from "./config.js";
import { FirebaseIdentityVerifier } from "./firebaseAuth.js";
import { FirestoreRestReader, FirestoreRestWriter } from "./firestoreClient.js";
import { createLogger } from "./logger.js";

const logger = createLogger();

function main(): void {
  const config = loadConfig();
  const identityVerifier = new FirebaseIdentityVerifier(
    config.firebaseProjectId,
    config.firebaseWebApiKey,
  );
  const dataReader = new FirestoreRestReader(
    config.firebaseProjectId,
    config.firestoreDatabaseId,
  );
  const dataWriter = new FirestoreRestWriter(
    config.firebaseProjectId,
    config.firestoreDatabaseId,
  );

  const { app } = createApp({ config, identityVerifier, dataReader, dataWriter, logger });

  const server = app.listen(config.port, "0.0.0.0", () => {
    logger.info("Runs remote MCP server started", {
      port: config.port,
      nodeEnv: config.nodeEnv,
      projectId: config.firebaseProjectId,
      databaseId: config.firestoreDatabaseId,
    });
  });

  const shutdown = (signal: string) => {
    logger.info("Shutdown signal received", { signal });
    server.close(() => process.exit(0));
  };

  process.on("SIGTERM", () => shutdown("SIGTERM"));
  process.on("SIGINT", () => shutdown("SIGINT"));
}

main();
