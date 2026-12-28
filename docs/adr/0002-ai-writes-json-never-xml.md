# 2. The AI writes plan JSON, never JMeter XML

## Status

Accepted

## Context

JMeter's `.jmx` format can run scripts and build hosts at run time. A model asked for XML could produce elements
that run code or call hosts nobody checked.

## Decision

The AI drafts a Meteor plan in a small JSON format with a fixed schema. Java validates it, replaces the load with
the user's numbers, checks that every URL starts with the base URL, and only then builds the JMeter test tree.
For reports, Java computes the facts and the AI only words them; numbers it quotes are checked against the facts.

## Consequences

- Nothing the model writes can run code on a runner.
- Drafts can't use advanced JMeter features; users who need them upload a `.jmx` file, which goes through its own
  checks and needs `--allow-scripts` on the runner for scripts.
