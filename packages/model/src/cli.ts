/**
 * Command line entry point.
 *
 * Usage:  npm run validate                 -- validates data/example
 *         tsx packages/model/src/cli.ts validate <data-dir>
 *
 * Exit codes are the contract for CI and for an agent checking its own work:
 *   0  valid (warnings may still have been printed)
 *   1  the data is unusable: unreadable, unparseable, schema violation or rule error
 *   2  the command line was wrong: missing or unknown arguments
 */
import { loadDataDir, LoadError } from "./load.js";
import { formatFindings, ruleText, validateAll } from "./validate.js";

const USAGE = `usage: cli.ts validate <data-dir>

  <data-dir>  a directory holding one *.domain.yaml and one *.catalog.json
`;

async function validate(dir: string): Promise<number> {
  const { domain, catalog, domainFile, catalogFile } = await loadDataDir(dir);

  process.stdout.write(`domain   ${domainFile} (${domain.id}, languages: ${domain.languages.join(", ")})\n`);
  process.stdout.write(`catalog  ${catalogFile} (${catalog.items.length} item(s))\n\n`);

  const { errors, warnings } = validateAll(domain, catalog);

  if (warnings.length > 0) {
    process.stdout.write(`${warnings.length} warning(s):\n${formatFindings(warnings)}\n\n`);
  }

  if (errors.length > 0) {
    process.stderr.write(`${errors.length} error(s):\n${formatFindings(errors)}\n\n`);
    const codes = [...new Set(errors.map((e) => e.code))].sort();
    process.stderr.write("rules violated:\n");
    for (const code of codes) process.stderr.write(`  ${code}  ${ruleText(code)}\n`);
    return 1;
  }

  process.stdout.write(
    warnings.length > 0 ? "valid (with warnings)\n" : "valid\n",
  );
  return 0;
}

async function main(argv: readonly string[]): Promise<number> {
  const [command, ...rest] = argv;

  if (command === undefined || command === "--help" || command === "-h") {
    process.stdout.write(USAGE);
    return command === undefined ? 2 : 0;
  }

  if (command !== "validate") {
    process.stderr.write(`unknown command '${command}'\n\n${USAGE}`);
    return 2;
  }

  const [dir] = rest;
  if (dir === undefined) {
    process.stderr.write(`validate needs a data directory\n\n${USAGE}`);
    return 2;
  }

  return validate(dir);
}

main(process.argv.slice(2)).then(
  (code) => process.exit(code),
  (error: unknown) => {
    if (error instanceof LoadError) {
      process.stderr.write(`${error.message}\n`);
      process.exit(1);
    }
    process.stderr.write(`unexpected failure: ${(error as Error).stack ?? String(error)}\n`);
    process.exit(2);
  },
);
