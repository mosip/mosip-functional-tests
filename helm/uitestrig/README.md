# UITESTRIG

Helm chart to deploy UITESTRIG for `MOSIP` modules

## TL;DR

```console
$ helm repo add mosip https://mosip.github.io
$ helm install my-release mosip/uitestrig
```

## Module settings
Each entry in `modules` becomes one CronJob, `cronjob-uitestrig-<name>`. Besides `name`, `enabled` and
`image`, a module can set:

| Key | Description |
|---|---|
| `extraEnvVars`, `extraEnvVarsCM`, `extraEnvVarsSecret` | Extra env vars, configmaps and secrets for this module |
| `optionalEnvVarsSecret` | Secrets passed with `optional: true` (used when present) |
| `command`, `args` | Replace the chart's `command`/`args`; `command: []` keeps the image's entrypoint |
| `hostname` | Pod hostname |
| `javaOpts` | `JDK_JAVA_OPTIONS` for this module (default `additionalResources.javaOpts`; `""` leaves it empty) |
| `resources` | Container resources |

Modules that set none of these render as before.
